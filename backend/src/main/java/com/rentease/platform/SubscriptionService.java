package com.rentease.platform;

import com.rentease.common.ApiException;
import com.rentease.common.Money;
import com.rentease.contract.ContractService;
import com.rentease.file.FileStorageService;
import com.rentease.file.StoredFile;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import com.rentease.organization.OrganizationStatus;
import com.rentease.platform.SubscriptionDtos.*;
import com.rentease.setting.PlatformSettingsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The subscription flow. The building owner pays the system owner outside the app (for the billing
 * period agreed in the contract, or for extra building licences) and uploads the receipt with its
 * transaction ID; the system owner approves or rejects it. The system owner can also record a payment
 * received directly. Approval extends the subscription or adds the building licences.
 */
@Service
public class SubscriptionService {

    private final OrganizationRepository organizations;
    private final SubscriptionPaymentRepository payments;
    private final FileStorageService files;
    private final PlatformSettingsService settings;
    private final ContractService contracts;

    public SubscriptionService(OrganizationRepository organizations, SubscriptionPaymentRepository payments,
                               FileStorageService files, PlatformSettingsService settings, ContractService contracts) {
        this.organizations = organizations;
        this.payments = payments;
        this.files = files;
        this.settings = settings;
        this.contracts = contracts;
    }

    public record SubmitPaymentCommand(SubscriptionPaymentKind kind, Integer months, Integer extraBuildings,
                                       String transactionId, String paymentMethod, String payerName,
                                       LocalDate paymentDate, String note) {}

    @Transactional(readOnly = true)
    public SubscriptionOverview overview(UUID orgId) {
        Organization org = org(orgId);
        var list = payments.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream().map(PaymentResponse::from).toList();
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("instructions", settings.get(PlatformSettingsService.PAYMENT_INSTRUCTIONS, ""));
        options.put("methods", settings.getList(PlatformSettingsService.PAYMENT_METHODS));
        options.put("allowedMonths", allowedMonths(org));
        options.put("warningDays", settings.getInt(PlatformSettingsService.WARNING_DAYS, 14));
        options.put("accounts", settings.paymentAccounts());
        options.put("monthlyCharge", org.monthlyCharge());
        options.put("periodAmount", org.periodCharge());
        return new SubscriptionOverview(OrganizationSummary.from(org), List.of(PlanResponse.from(org.getPlan())), list,
                list.stream().anyMatch(p -> p.status() == SubscriptionPaymentStatus.PENDING),
                organizations.countBuildings(orgId), remainingMonths(org), options);
    }

    /** Lengths the owner may pay for: multiples of the agreed billing period, from the allowed list. */
    public List<Integer> allowedMonths(Organization org) {
        int period = Math.max(1, org.getBillingPeriodMonths());
        // The agreed billing period is always offered, plus any longer multiples from the system settings.
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(period), settings.allowedMonths().stream().filter(m -> m % period == 0))
                .distinct().sorted().toList();
    }

    /** Whole months left in the paid period (at least 1), used to price extra building licences. */
    public int remainingMonths(Organization org) {
        if (org.getSubscriptionEndsAt() == null || !org.getSubscriptionEndsAt().isAfter(Instant.now())) return 1;
        long days = ChronoUnit.DAYS.between(Instant.now(), org.getSubscriptionEndsAt());
        return (int) Math.max(1, (days + 29) / 30);
    }

    /** Works out what a payment covers and how much it costs, from the contract terms. */
    private SubscriptionPayment price(Organization org, SubmitPaymentCommand cmd) {
        if (org.getPlan() == null) throw ApiException.badRequest("NO_PLAN", "No plan is set for this organization");
        SubscriptionPaymentKind kind = cmd.kind() == null ? SubscriptionPaymentKind.SUBSCRIPTION : cmd.kind();
        SubscriptionPayment p = new SubscriptionPayment();
        p.setOrganization(org);
        p.setPlan(org.getPlan());
        p.setCurrency(org.getPlan().getCurrency());
        p.setKind(kind);
        if (kind == SubscriptionPaymentKind.SUBSCRIPTION) {
            int months = cmd.months() == null ? org.getBillingPeriodMonths() : cmd.months();
            if (months < 1 || months > 60 || months % Math.max(1, org.getBillingPeriodMonths()) != 0) {
                throw ApiException.badRequest("INVALID_MONTHS",
                        "Pay for whole billing periods of " + org.getBillingPeriodMonths() + " month(s)");
            }
            p.setMonths(months);
            p.setAmount(Money.of(org.monthlyCharge().multiply(BigDecimal.valueOf(months))));
        } else {
            if (org.getLicensedBuildings() == null) {
                throw ApiException.badRequest("UNLIMITED_BUILDINGS", "Your agreement already allows unlimited buildings");
            }
            if (!org.isOperational(Instant.now())) {
                throw ApiException.badRequest("SUBSCRIPTION_INACTIVE", "Renew the subscription before adding buildings");
            }
            int count = cmd.extraBuildings() == null ? 1 : cmd.extraBuildings();
            if (count < 1 || count > 100) throw ApiException.badRequest("INVALID_COUNT", "Choose between 1 and 100 buildings");
            int months = remainingMonths(org);
            p.setExtraBuildings(count);
            p.setMonths(months);
            p.setAmount(Money.of(org.getExtraBuildingFee().multiply(BigDecimal.valueOf((long) count * months))));
        }
        return p;
    }

    /** Price preview for the subscription page. */
    @Transactional(readOnly = true)
    public Map<String, Object> quote(UUID orgId, SubscriptionPaymentKind kind, Integer months, Integer extraBuildings) {
        SubscriptionPayment p = price(org(orgId), new SubmitPaymentCommand(kind, months, extraBuildings, null, null, null, null, null));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kind", p.getKind());
        out.put("months", p.getMonths());
        out.put("extraBuildings", p.getExtraBuildings());
        out.put("amount", p.getAmount());
        out.put("currency", p.getCurrency());
        return out;
    }

    @Transactional
    public SubscriptionPayment submit(UUID orgId, SubmitPaymentCommand cmd, MultipartFile receipt) {
        Organization org = org(orgId);
        if (org.getStatus() == OrganizationStatus.SUSPENDED) {
            throw ApiException.forbidden("This organization is suspended. Please contact support.");
        }
        if (payments.existsByOrganizationIdAndStatus(orgId, SubscriptionPaymentStatus.PENDING)) {
            throw ApiException.conflict("PAYMENT_ALREADY_PENDING", "A payment is already waiting for approval");
        }
        SubscriptionPayment p = price(org, cmd);
        fillPayer(p, cmd, true);
        p.setReceiptFile(files.store(receipt, orgId));
        payments.save(p);
        if (p.getKind() == SubscriptionPaymentKind.SUBSCRIPTION
                && (org.getStatus() == OrganizationStatus.PENDING_PAYMENT || org.getStatus() == OrganizationStatus.EXPIRED)) {
            org.setStatus(OrganizationStatus.PENDING_APPROVAL);
        }
        return p;
    }

    /** The system owner records a payment received directly (cash, bank deposit...) and it is approved at once. */
    @Transactional
    public SubscriptionPayment recordByAdmin(UUID orgId, SubmitPaymentCommand cmd, MultipartFile receipt, UUID adminId) {
        Organization org = org(orgId);
        if (payments.existsByOrganizationIdAndStatus(orgId, SubscriptionPaymentStatus.PENDING)) {
            throw ApiException.conflict("PAYMENT_ALREADY_PENDING", "Review the payment that is waiting for approval first");
        }
        SubscriptionPayment p = price(org, cmd);
        fillPayer(p, cmd, false);
        p.setRecordedByAdmin(true);
        if (receipt != null && !receipt.isEmpty()) p.setReceiptFile(files.store(receipt, orgId));
        payments.save(p);
        return approve(p.getId(), adminId, cmd.note());
    }

    private void fillPayer(SubscriptionPayment p, SubmitPaymentCommand cmd, boolean receiptRequired) {
        String txn = cmd.transactionId() == null ? "" : cmd.transactionId().trim();
        if (txn.length() < 4 || txn.length() > 120) {
            throw ApiException.badRequest("INVALID_TRANSACTION_ID", "Enter the transaction ID from the receipt (4-120 characters)");
        }
        if (payments.existsByTransactionIdIgnoreCase(txn)) {
            throw ApiException.conflict("DUPLICATE_TRANSACTION_ID", "This transaction ID has already been submitted");
        }
        if (cmd.paymentMethod() == null || cmd.paymentMethod().isBlank()) {
            throw ApiException.badRequest("PAYMENT_METHOD_REQUIRED", "Choose how the payment was made");
        }
        if (cmd.paymentDate() != null && cmd.paymentDate().isAfter(LocalDate.now())) {
            throw ApiException.badRequest("FUTURE_DATE", "The payment date cannot be in the future");
        }
        p.setTransactionId(txn);
        p.setPaymentMethod(cmd.paymentMethod().trim());
        p.setPayerName(cmd.payerName());
        p.setPaymentDate(cmd.paymentDate() == null ? LocalDate.now() : cmd.paymentDate());
        p.setNote(cmd.note());
    }

    @Transactional
    public SubscriptionPayment approve(UUID paymentId, UUID reviewerId, String note) {
        SubscriptionPayment p = pending(paymentId);
        Organization org = p.getOrganization();
        if (!contracts.hasSignedContract(org)) {
            throw ApiException.badRequest("CONTRACT_NOT_SIGNED", "Sign the contract with this organization before approving payments");
        }
        Instant now = Instant.now();
        p.setStatus(SubscriptionPaymentStatus.APPROVED);
        p.setReviewNote(note);
        p.setReviewedBy(reviewerId);
        p.setReviewedAt(now);

        if (p.getKind() == SubscriptionPaymentKind.EXTRA_BUILDINGS) {
            if (org.getLicensedBuildings() != null) org.setLicensedBuildings(org.getLicensedBuildings() + p.getExtraBuildings());
            p.setPeriodStart(now);
            p.setPeriodEnd(org.getSubscriptionEndsAt());
            return p;
        }
        // Renewals stack on top of the time that is still left.
        Instant start = org.getSubscriptionEndsAt() != null && org.getSubscriptionEndsAt().isAfter(now)
                ? org.getSubscriptionEndsAt() : now;
        Instant end = start.atZone(ZoneOffset.UTC).plusMonths(p.getMonths()).toInstant();
        p.setPeriodStart(start);
        p.setPeriodEnd(end);
        org.setSubscriptionEndsAt(end);
        if (org.getStatus() != OrganizationStatus.SUSPENDED) org.setStatus(OrganizationStatus.ACTIVE);
        return p;
    }

    @Transactional
    public SubscriptionPayment reject(UUID paymentId, UUID reviewerId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest("REASON_REQUIRED", "Give a reason so the owner can correct the payment");
        }
        SubscriptionPayment p = pending(paymentId);
        p.setStatus(SubscriptionPaymentStatus.REJECTED);
        p.setReviewNote(reason.trim());
        p.setReviewedBy(reviewerId);
        p.setReviewedAt(Instant.now());

        Organization org = p.getOrganization();
        if (org.getStatus() == OrganizationStatus.PENDING_APPROVAL) {
            org.setStatus(org.getSubscriptionEndsAt() == null ? OrganizationStatus.PENDING_PAYMENT : OrganizationStatus.EXPIRED);
        }
        return p;
    }

    private SubscriptionPayment pending(UUID id) {
        SubscriptionPayment p = payments.findById(id).orElseThrow(() -> ApiException.notFound("Payment"));
        if (p.getStatus() != SubscriptionPaymentStatus.PENDING) {
            throw ApiException.conflict("PAYMENT_ALREADY_REVIEWED", "This payment was already " + p.getStatus().name().toLowerCase());
        }
        return p;
    }

    private Organization org(UUID id) {
        return organizations.findById(id).orElseThrow(() -> ApiException.notFound("Organization"));
    }

    /** Daily: marks organizations whose paid period has ended as EXPIRED. */
    @Transactional
    public int expireSubscriptions() {
        var expired = organizations.findActiveExpiredBy(Instant.now());
        expired.forEach(o -> o.setStatus(OrganizationStatus.EXPIRED));
        return expired.size();
    }
}
