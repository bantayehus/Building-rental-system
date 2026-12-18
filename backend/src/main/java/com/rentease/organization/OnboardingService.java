package com.rentease.organization;

import com.rentease.common.ApiException;
import com.rentease.contract.ContractService;
import com.rentease.platform.SubscriptionPlan;
import com.rentease.platform.SubscriptionPlanRepository;
import com.rentease.setting.PlatformSettingsService;
import com.rentease.user.AppUser;
import com.rentease.user.AppUserRepository;
import com.rentease.user.Role;
import jakarta.validation.constraints.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Creates a building owner's organization, owner login, default settings and a draft contract.
 * Used when the system owner registers an owner, and for self sign-up when it is enabled.
 * Commercial terms default to the chosen plan and can be negotiated per owner.
 */
@Service
public class OnboardingService {

    private final OrganizationRepository organizations;
    private final SubscriptionPlanRepository plans;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final OrganizationProvisioner provisioner;
    private final PlatformSettingsService settings;
    private final ContractService contracts;
    private final TransactionTemplate tx;

    public OnboardingService(OrganizationRepository organizations, SubscriptionPlanRepository plans, AppUserRepository users,
                             PasswordEncoder encoder, OrganizationProvisioner provisioner, PlatformSettingsService settings,
                             ContractService contracts, TransactionTemplate tx) {
        this.organizations = organizations;
        this.plans = plans;
        this.users = users;
        this.encoder = encoder;
        this.provisioner = provisioner;
        this.settings = settings;
        this.contracts = contracts;
        this.tx = tx;
    }

    /** Organization, owner and agreed terms. Fee fields left empty take the plan's values. */
    public record OnboardRequest(@NotBlank @Size(max = 200) String organizationName,
                                 @NotBlank @Size(max = 200) String ownerName,
                                 @NotBlank @Size(max = 50) String phone,
                                 @Email @Size(max = 200) String email,
                                 @Size(max = 500) String address,
                                 @Size(max = 50) String tin,
                                 @NotBlank @Size(min = 8, max = 100) String password,
                                 @NotNull UUID planId,
                                 @DecimalMin("0") BigDecimal monthlyFee,
                                 @Min(1) Integer includedBuildings,
                                 @DecimalMin("0") BigDecimal extraBuildingFee,
                                 @Min(1) Integer licensedBuildings,
                                 @NotNull @Min(1) @Max(60) Integer billingPeriodMonths,
                                 LocalDate contractStartDate,
                                 @Min(0) @Max(365) Integer trialDays,
                                 LocalDate paidUntil,
                                 @Size(max = 4000) String specialTerms) {}

    public Organization onboard(OnboardRequest r) {
        String phone = settings.phone(r.phone());
        if (r.paidUntil() != null && r.paidUntil().isBefore(LocalDate.now())) {
            throw ApiException.badRequest("PAST_DATE", "'Already paid until' cannot be in the past");
        }
        if (r.licensedBuildings() != null && r.includedBuildings() != null && r.licensedBuildings() < r.includedBuildings()) {
            throw ApiException.badRequest("INVALID_BUILDINGS", "The number of buildings cannot be less than the buildings included in the fee");
        }
        if (users.existsByPhone(phone)) {
            throw ApiException.conflict("PHONE_TAKEN", "An account with this phone number already exists");
        }
        Organization org = tx.execute(status -> {
            SubscriptionPlan plan = plans.findById(r.planId()).filter(SubscriptionPlan::isActive)
                    .orElseThrow(() -> ApiException.badRequest("INVALID_PLAN", "Choose an available plan"));
            Organization o = new Organization();
            o.setName(r.organizationName().trim());
            o.setSlug(uniqueSlug(r.organizationName()));
            o.setPhone(phone);
            o.setEmail(r.email() == null || r.email().isBlank() ? null : r.email().trim().toLowerCase());
            o.setAddress(r.address());
            o.setTin(r.tin());
            o.setPlan(plan);
            BigDecimal extraFee = r.extraBuildingFee() != null ? r.extraBuildingFee() : settings.defaultExtraBuildingFee();
            applyTerms(o, plan, r.monthlyFee(), r.includedBuildings(), extraFee, r.licensedBuildings(), r.billingPeriodMonths());
            o.setSpecialTerms(r.specialTerms());
            // No payment is taken at registration. The owner starts on the trial, or on a date already paid,
            // or waits for the first payment (uploaded later from their Subscription page).
            int trialDays = r.trialDays() != null ? r.trialDays() : settings.getInt(PlatformSettingsService.TRIAL_DAYS, 0);
            LocalDate today = LocalDate.now();
            if (r.paidUntil() != null && !r.paidUntil().isBefore(today)) {
                o.setStatus(OrganizationStatus.ACTIVE);
                o.setSubscriptionEndsAt(r.paidUntil().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
            } else if (trialDays > 0) {
                o.setStatus(OrganizationStatus.ACTIVE);
                o.setTrialEndsOn(today.plusDays(trialDays));
                o.setSubscriptionEndsAt(Instant.now().plus(trialDays, ChronoUnit.DAYS));
            } else {
                o.setStatus(OrganizationStatus.PENDING_PAYMENT);
            }
            organizations.save(o);

            AppUser u = new AppUser();
            u.setOrgId(o.getId());
            u.setPhone(phone);
            u.setEmail(r.email());
            u.setFullName(r.ownerName().trim());
            u.setRole(Role.OWNER);
            u.setPasswordHash(encoder.encode(r.password()));
            users.save(u);
            return o;
        });
        provisioner.provision(org.getId());
        contracts.generate(org.getId(), r.contractStartDate());
        return organizations.findById(org.getId()).orElseThrow();
    }

    /** Sets the commercial terms; empty values fall back to the plan. */
    public static void applyTerms(Organization o, SubscriptionPlan plan, BigDecimal monthlyFee, Integer includedBuildings,
                                  BigDecimal extraBuildingFee, Integer licensedBuildings, Integer billingPeriodMonths) {
        o.setPlan(plan);
        o.setMonthlyFee(monthlyFee == null ? plan.getMonthlyPrice() : monthlyFee);
        Integer included = includedBuildings == null ? plan.getMaxBuildings() : includedBuildings;
        o.setIncludedBuildings(included);
        o.setExtraBuildingFee(extraBuildingFee == null ? plan.getExtraBuildingFee() : extraBuildingFee);
        Integer licensed = licensedBuildings == null ? included : licensedBuildings;
        if (licensed != null && included != null && licensed < included) licensed = included;
        o.setLicensedBuildings(licensed);
        o.setBillingPeriodMonths(billingPeriodMonths == null ? 1 : billingPeriodMonths);
    }

    private String uniqueSlug(String name) {
        String base = Normalizer.normalize(name, Normalizer.Form.NFD).toLowerCase()
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (base.isEmpty()) base = "org";
        if (base.length() > 60) base = base.substring(0, 60);
        String slug = base;
        int i = 2;
        while (organizations.existsBySlug(slug)) slug = base + "-" + i++;
        return slug;
    }
}
