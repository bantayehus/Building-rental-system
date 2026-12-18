package com.rentease.contract;

import com.rentease.common.ApiException;
import com.rentease.common.Templates;
import com.rentease.notification.Notification.Channel;
import com.rentease.notification.NotificationService;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import com.rentease.setting.PlatformSettingsService;
import com.rentease.user.AppUser;
import com.rentease.user.AppUserRepository;
import com.rentease.user.Role;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Contracts between the system owner and building owners. The letter is generated from the
 * configurable template (System settings → contract.template) and the agreed terms, can be edited
 * while it is a draft, printed, and then marked as signed.
 */
@Service
public class ContractService {

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy");

    private final PlatformContractRepository contracts;
    private final OrganizationRepository organizations;
    private final AppUserRepository users;
    private final PlatformSettingsService settings;
    private final NotificationService notifications;

    public ContractService(PlatformContractRepository contracts, OrganizationRepository organizations,
                           AppUserRepository users, PlatformSettingsService settings, NotificationService notifications) {
        this.contracts = contracts;
        this.organizations = organizations;
        this.users = users;
        this.settings = settings;
        this.notifications = notifications;
    }

    public record SignRequest(@NotNull LocalDate signedOn, @Size(max = 200) String ownerSignatory,
                              @Size(max = 200) String platformSignatory) {}

    public record BodyRequest(@Size(max = 200) String title, @NotNull @Size(max = 50000) String body) {}

    public record ContractResponse(UUID id, UUID organizationId, String organizationName, String contractNumber,
                                   String planName, BigDecimal monthlyFee, String currency, Integer includedBuildings,
                                   BigDecimal extraBuildingFee, Integer licensedBuildings, int billingPeriodMonths,
                                   LocalDate startDate, String title, String body, ContractStatus status,
                                   String ownerSignatory, String platformSignatory, LocalDate signedOn,
                                   boolean acceptedOnline, Instant createdAt, Instant sharedAt, String specialTerms,
                                   BigDecimal monthlyCharge, BigDecimal periodAmount) {
        public static ContractResponse from(PlatformContract c) {
            BigDecimal monthly = chargeOf(c);
            return new ContractResponse(c.getId(), c.getOrganization().getId(), c.getOrganization().getName(),
                    c.getContractNumber(), c.getPlan() == null ? null : c.getPlan().getName(), c.getMonthlyFee(),
                    c.getCurrency(), c.getIncludedBuildings(), c.getExtraBuildingFee(), c.getLicensedBuildings(),
                    c.getBillingPeriodMonths(), c.getStartDate(), c.getTitle(), c.getBody(), c.getStatus(),
                    c.getOwnerSignatory(), c.getPlatformSignatory(), c.getSignedOn(), c.isAcceptedOnline(), c.getCreatedAt(),
                    c.getSharedAt(), c.getSpecialTerms(), monthly, monthly.multiply(BigDecimal.valueOf(c.getBillingPeriodMonths())));
        }
    }

    /** Base fee plus the fee for every licensed building above those included. */
    static BigDecimal chargeOf(PlatformContract c) {
        BigDecimal base = c.getMonthlyFee() == null ? BigDecimal.ZERO : c.getMonthlyFee();
        if (c.getLicensedBuildings() == null || c.getIncludedBuildings() == null) return base;
        int extra = Math.max(0, c.getLicensedBuildings() - c.getIncludedBuildings());
        BigDecimal fee = c.getExtraBuildingFee() == null ? BigDecimal.ZERO : c.getExtraBuildingFee();
        return base.add(fee.multiply(BigDecimal.valueOf(extra)));
    }

    /** Prepares a new draft from the organization's current terms. An existing draft is replaced. */
    @Transactional
    public PlatformContract generate(UUID orgId, LocalDate startDate) {
        Organization org = organizations.findById(orgId).orElseThrow(() -> ApiException.notFound("Organization"));
        PlatformContract c = contracts.findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(orgId, ContractStatus.DRAFT)
                .orElseGet(() -> {
                    PlatformContract n = new PlatformContract();
                    n.setOrganization(org);
                    n.setContractNumber(String.format("C-%d-%04d", LocalDate.now().getYear(), contracts.nextNumber()));
                    return n;
                });
        c.setPlan(org.getPlan());
        c.setMonthlyFee(org.getMonthlyFee() == null ? BigDecimal.ZERO : org.getMonthlyFee());
        c.setCurrency(org.getPlan() == null ? "ETB" : org.getPlan().getCurrency());
        c.setIncludedBuildings(org.getIncludedBuildings());
        c.setExtraBuildingFee(org.getExtraBuildingFee());
        c.setLicensedBuildings(org.getLicensedBuildings());
        c.setBillingPeriodMonths(org.getBillingPeriodMonths());
        c.setSpecialTerms(org.getSpecialTerms());
        c.setStartDate(startDate == null ? (c.getStartDate() == null ? LocalDate.now() : c.getStartDate()) : startDate);
        c.setTitle(settings.get(PlatformSettingsService.CONTRACT_TITLE, "Software Subscription Agreement"));
        c.setPlatformSignatory(settings.get(PlatformSettingsService.CONTRACT_SIGNATORY, "System owner"));
        c.setBody(Templates.render(settings.get(PlatformSettingsService.CONTRACT_TEMPLATE, ""), values(org, c)));
        return contracts.save(c);
    }

    /** The placeholders available in the contract template. */
    public Map<String, Object> values(Organization org, PlatformContract c) {
        AppUser owner = users.findFirstByOrgIdAndRoleOrderByCreatedAtAsc(org.getId(), Role.OWNER).orElse(null);
        Map<String, Object> v = new HashMap<>();
        v.put("contract_number", c.getContractNumber());
        v.put("date", LocalDate.now().format(DATE));
        v.put("system_name", settings.get(PlatformSettingsService.SYSTEM_NAME, "RentEase"));
        v.put("platform_signatory", settings.get(PlatformSettingsService.CONTRACT_SIGNATORY, "System owner"));
        v.put("support_phone", settings.get(PlatformSettingsService.SUPPORT_PHONE, ""));
        v.put("organization", org.getName());
        v.put("owner_name", owner == null ? "" : owner.getFullName());
        v.put("owner_phone", owner == null ? nz(org.getPhone()) : owner.getPhone());
        v.put("owner_address", nz(org.getAddress()));
        v.put("tin", org.getTin() == null || org.getTin().isBlank() ? "-" : org.getTin());
        v.put("plan", org.getPlan() == null ? "custom" : org.getPlan().getName());
        v.put("currency", c.getCurrency());
        v.put("monthly_fee", Templates.money(c.getMonthlyFee()));
        v.put("included_buildings", c.getIncludedBuildings() == null ? "unlimited" : c.getIncludedBuildings());
        v.put("extra_building_fee", Templates.money(c.getExtraBuildingFee()));
        v.put("licensed_buildings", c.getLicensedBuildings() == null ? "unlimited" : c.getLicensedBuildings());
        v.put("billing_period", Templates.period(c.getBillingPeriodMonths()));
        v.put("period_amount", Templates.money(org.periodCharge()));
        v.put("start_date", c.getStartDate() == null ? "" : c.getStartDate().format(DATE));
        v.put("monthly_charge", Templates.money(chargeOf(c)));
        var accounts = settings.paymentAccounts();
        v.put("payment_accounts", accounts.isEmpty() ? "- (the Provider will give the account details)"
                : String.join("\n", accounts.stream().map(PlatformSettingsService.PaymentAccount::line).toList()));
        v.put("special_terms", c.getSpecialTerms() == null || c.getSpecialTerms().isBlank() ? ""
                : "\n\n8. Special terms. " + c.getSpecialTerms().trim());
        v.put("trial_text", trialText(org, c));
        return v;
    }

    /** ", with a free trial until 5 March 2027" when the owner was given a free trial, otherwise empty. */
    private static String trialText(Organization org, PlatformContract c) {
        LocalDate end = org.getTrialEndsOn();
        if (end == null || c.getStartDate() == null || !end.isAfter(c.getStartDate())) return "";
        return ", with a free trial until " + end.format(DATE);
    }

    @Transactional
    public PlatformContract updateBody(UUID contractId, BodyRequest r) {
        PlatformContract c = contract(contractId);
        if (c.getStatus() != ContractStatus.DRAFT) {
            throw ApiException.badRequest("CONTRACT_SIGNED", "A signed contract cannot be changed. Generate a new version instead.");
        }
        if (r.title() != null && !r.title().isBlank()) c.setTitle(r.title().trim());
        c.setBody(r.body());
        return c;
    }

    /** Marks the current draft as signed by both sides; the organization's contract date is updated. */
    @Transactional
    public PlatformContract sign(UUID orgId, SignRequest r, boolean online) {
        PlatformContract c = contracts.findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(orgId, ContractStatus.DRAFT)
                .orElseThrow(() -> ApiException.badRequest("NO_DRAFT_CONTRACT", "There is no contract waiting to be signed"));
        if (r.signedOn().isAfter(LocalDate.now())) throw ApiException.badRequest("FUTURE_DATE", "The signing date cannot be in the future");
        contracts.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .filter(x -> x.getStatus() == ContractStatus.SIGNED)
                .forEach(x -> x.setStatus(ContractStatus.SUPERSEDED));
        AppUser owner = users.findFirstByOrgIdAndRoleOrderByCreatedAtAsc(orgId, Role.OWNER).orElse(null);
        c.setStatus(ContractStatus.SIGNED);
        c.setSignedOn(r.signedOn());
        c.setAcceptedOnline(online);
        c.setOwnerSignatory(blank(r.ownerSignatory()) ? (owner == null ? null : owner.getFullName()) : r.ownerSignatory().trim());
        if (!blank(r.platformSignatory())) c.setPlatformSignatory(r.platformSignatory().trim());
        c.getOrganization().setContractSignedOn(r.signedOn());
        // A signed contract binds both sides, so the owner can always see it.
        if (c.getSharedAt() == null) c.setSharedAt(Instant.now());
        return c;
    }

    /**
     * Makes the latest agreement visible to the owner in the app and tells them by SMS/email
     * (when those channels are turned on). Can be repeated, e.g. after the terms change.
     */
    @Transactional
    public PlatformContract share(UUID orgId) {
        PlatformContract c = contracts.findFirstByOrganizationIdOrderByCreatedAtDesc(orgId)
                .orElseThrow(() -> ApiException.badRequest("NO_CONTRACT", "There is no agreement to share yet"));
        c.setSharedAt(Instant.now());
        Organization org = c.getOrganization();
        AppUser owner = users.findFirstByOrgIdAndRoleOrderByCreatedAtAsc(orgId, Role.OWNER).orElse(null);
        if (owner != null) {
            Map<String, Object> v = values(org, c);
            String key = "contract-share:" + c.getId() + ":" + c.getSharedAt().toEpochMilli();
            notifications.send(new NotificationService.Message(orgId, Channel.SMS, owner.getPhone(), null,
                    Templates.render(settings.get(PlatformSettingsService.SHARE_SMS, ""), v), "AGREEMENT_SHARED", c.getId(), key + ":sms"));
            notifications.send(new NotificationService.Message(orgId, Channel.EMAIL, owner.getEmail(),
                    Templates.render(settings.get(PlatformSettingsService.SHARE_EMAIL_SUBJECT, "Your service agreement"), v),
                    Templates.render(settings.get(PlatformSettingsService.SHARE_EMAIL, ""), v), "AGREEMENT_SHARED", c.getId(), key + ":email"));
        }
        return c;
    }

    /** The owner's agreements: only those shared with them, newest first. */
    @Transactional(readOnly = true)
    public List<ContractResponse> listShared(UUID orgId) {
        return contracts.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .filter(c -> c.getSharedAt() != null).map(ContractResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ContractResponse> list(UUID orgId) {
        return contracts.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream().map(ContractResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ContractResponse latest(UUID orgId) {
        return contracts.findFirstByOrganizationIdOrderByCreatedAtDesc(orgId).map(ContractResponse::from).orElse(null);
    }

    @Transactional(readOnly = true)
    public ContractResponse get(UUID id) {
        return ContractResponse.from(contract(id));
    }

    /** True when the organization has a signed contract (or contracts are not required). */
    public boolean hasSignedContract(Organization org) {
        return !settings.getBool(PlatformSettingsService.CONTRACT_REQUIRED, true) || org.getContractSignedOn() != null;
    }

    private PlatformContract contract(UUID id) {
        return contracts.findById(id).orElseThrow(() -> ApiException.notFound("Contract"));
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    private static String nz(String s) { return s == null ? "" : s; }
}
