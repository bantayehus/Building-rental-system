package com.rentease.platform;

import com.rentease.common.ApiException;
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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The subscription flow: the building owner pays the system owner outside the app, uploads the
 * receipt with its transaction ID, and the system owner approves or rejects it. Approval extends
 * the subscription and re-opens the organization's features.
 */
@Service
public class SubscriptionService {

    private final OrganizationRepository organizations;
    private final SubscriptionPlanRepository plans;
    private final SubscriptionPaymentRepository payments;
    private final FileStorageService files;
    private final PlatformSettingsService settings;

    public SubscriptionService(OrganizationRepository organizations, SubscriptionPlanRepository plans,
                               SubscriptionPaymentRepository payments, FileStorageService files,
                               PlatformSettingsService settings) {
        this.organizations = organizations;
        this.plans = plans;
        this.payments = payments;
        this.files = files;
        this.settings = settings;
    }

    public record SubmitPaymentCommand(UUID planId, int months, String transactionId, String paymentMethod,
                                       String payerName, LocalDate paymentDate, String note) {}

    @Transactional(readOnly = true)
    public SubscriptionOverview overview(UUID orgId) {
        Organization org = organizations.findById(orgId).orElseThrow(() -> ApiException.notFound("Organization"));
        var list = payments.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream().map(PaymentResponse::from).toList();
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("instructions", settings.get(PlatformSettingsService.PAYMENT_INSTRUCTIONS, ""));
        options.put("methods", settings.getList(PlatformSettingsService.PAYMENT_METHODS));
        options.put("allowedMonths", settings.allowedMonths());
        return new SubscriptionOverview(OrganizationSummary.from(org),
                plans.findByActiveTrueOrderBySortOrderAscNameAsc().stream().map(PlanResponse::from).toList(),
                list, list.stream().anyMatch(p -> p.status() == SubscriptionPaymentStatus.PENDING), options);
    }

    @Transactional
    public SubscriptionPayment submit(UUID orgId, SubmitPaymentCommand cmd, MultipartFile receipt) {
        Organization org = organizations.findById(orgId).orElseThrow(() -> ApiException.notFound("Organization"));
        if (org.getStatus() == OrganizationStatus.SUSPENDED) {
            throw ApiException.forbidden("This organization is suspended. Please contact support.");
        }
        if (payments.existsByOrganizationIdAndStatus(orgId, SubscriptionPaymentStatus.PENDING)) {
            throw ApiException.conflict("PAYMENT_ALREADY_PENDING", "A payment is already waiting for approval");
        }
        if (!settings.allowedMonths().contains(cmd.months())) {
            throw ApiException.badRequest("INVALID_MONTHS", "Choose one of these lengths: " + settings.allowedMonths() + " months");
        }
        String txn = cmd.transactionId() == null ? "" : cmd.transactionId().trim();
        if (txn.length() < 4 || txn.length() > 120) {
            throw ApiException.badRequest("INVALID_TRANSACTION_ID", "Enter the transaction ID from your receipt (4-120 characters)");
        }
        if (payments.existsByTransactionIdIgnoreCase(txn)) {
            throw ApiException.conflict("DUPLICATE_TRANSACTION_ID", "This transaction ID has already been submitted");
        }
        if (cmd.paymentMethod() == null || cmd.paymentMethod().isBlank()) {
            throw ApiException.badRequest("PAYMENT_METHOD_REQUIRED", "Choose how you paid");
        }
        SubscriptionPlan plan = plans.findById(cmd.planId()).filter(SubscriptionPlan::isActive)
                .orElseThrow(() -> ApiException.badRequest("INVALID_PLAN", "Choose an available plan"));
        StoredFile file = files.store(receipt, orgId);

        SubscriptionPayment p = new SubscriptionPayment();
        p.setOrganization(org);
        p.setPlan(plan);
        p.setMonths(cmd.months());
        p.setAmount(plan.getMonthlyPrice().multiply(BigDecimal.valueOf(cmd.months())));
        p.setCurrency(plan.getCurrency());
        p.setTransactionId(txn);
        p.setPaymentMethod(cmd.paymentMethod().trim());
        p.setPayerName(cmd.payerName());
        p.setPaymentDate(cmd.paymentDate());
        p.setNote(cmd.note());
        p.setReceiptFile(file);
        payments.save(p);

        if (org.getStatus() == OrganizationStatus.PENDING_PAYMENT || org.getStatus() == OrganizationStatus.EXPIRED) {
            org.setStatus(OrganizationStatus.PENDING_APPROVAL);
        }
        return p;
    }

    @Transactional
    public SubscriptionPayment approve(UUID paymentId, UUID reviewerId, String note) {
        SubscriptionPayment p = pending(paymentId);
        Organization org = p.getOrganization();
        Instant now = Instant.now();
        // Renewals stack on top of the time that is still left.
        Instant start = org.getSubscriptionEndsAt() != null && org.getSubscriptionEndsAt().isAfter(now)
                ? org.getSubscriptionEndsAt() : now;
        Instant end = start.atZone(ZoneOffset.UTC).plusMonths(p.getMonths()).toInstant();

        p.setStatus(SubscriptionPaymentStatus.APPROVED);
        p.setReviewNote(note);
        p.setReviewedBy(reviewerId);
        p.setReviewedAt(now);
        p.setPeriodStart(start);
        p.setPeriodEnd(end);

        org.setPlan(p.getPlan());
        org.setSubscriptionEndsAt(end);
        if (org.getStatus() != OrganizationStatus.SUSPENDED) {
            org.setStatus(OrganizationStatus.ACTIVE);
        }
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

    /** Daily: marks organizations whose paid period has ended as EXPIRED. */
    @Transactional
    public int expireSubscriptions() {
        var expired = organizations.findActiveExpiredBy(Instant.now());
        expired.forEach(o -> o.setStatus(OrganizationStatus.EXPIRED));
        return expired.size();
    }
}
