package com.rentease.user;

import com.rentease.common.ApiException;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationProvisioner;
import com.rentease.organization.OrganizationRepository;
import com.rentease.organization.OrganizationStatus;
import com.rentease.platform.SubscriptionDtos.OrganizationSummary;
import com.rentease.platform.SubscriptionPlan;
import com.rentease.platform.SubscriptionPlanRepository;
import com.rentease.security.AuthUser;
import com.rentease.security.JwtService;
import com.rentease.setting.OrgSettingsService;
import com.rentease.setting.OrgSettingsService.SettingsResponse;
import com.rentease.setting.PlatformSettingsService;
import com.rentease.user.UserDtos.UserResponse;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.text.Normalizer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class AuthService {

    private final AppUserRepository users;
    private final OrganizationRepository organizations;
    private final SubscriptionPlanRepository plans;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final OrganizationProvisioner provisioner;
    private final PlatformSettingsService platformSettings;
    private final OrgSettingsService orgSettings;
    private final TransactionTemplate tx;
    private final com.rentease.tenancy.TenantTx tenantTx;

    public AuthService(AppUserRepository users, OrganizationRepository organizations, SubscriptionPlanRepository plans,
                       PasswordEncoder encoder, JwtService jwt, OrganizationProvisioner provisioner,
                       PlatformSettingsService platformSettings, OrgSettingsService orgSettings, TransactionTemplate tx,
                       com.rentease.tenancy.TenantTx tenantTx) {
        this.users = users;
        this.organizations = organizations;
        this.plans = plans;
        this.encoder = encoder;
        this.jwt = jwt;
        this.provisioner = provisioner;
        this.platformSettings = platformSettings;
        this.orgSettings = orgSettings;
        this.tx = tx;
        this.tenantTx = tenantTx;
    }

    public record RegisterRequest(@NotBlank @Size(max = 200) String organizationName,
                                  @NotBlank @Size(max = 200) String ownerName,
                                  @NotBlank @Email String email,
                                  @NotBlank @Size(max = 50) String phone,
                                  @Size(max = 500) String address,
                                  @NotBlank @Size(min = 8, max = 100) String password,
                                  @NotNull UUID planId) {}

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 100) String newPassword) {}

    public record MeResponse(UserResponse user, OrganizationSummary organization, SettingsResponse settings) {}

    public record AuthResponse(String token, long expiresInMinutes, MeResponse me) {}

    /** Registers a building owner and their organization. Business features open after payment approval (or during a trial). */
    public AuthResponse register(RegisterRequest r) {
        if (users.existsByEmailIgnoreCase(r.email())) {
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
        AppUser owner = tx.execute(status -> {
            SubscriptionPlan plan = plans.findById(r.planId()).filter(SubscriptionPlan::isActive)
                    .orElseThrow(() -> ApiException.badRequest("INVALID_PLAN", "Choose an available plan"));
            Organization org = new Organization();
            org.setName(r.organizationName().trim());
            org.setSlug(uniqueSlug(r.organizationName()));
            org.setEmail(r.email().trim().toLowerCase());
            org.setPhone(r.phone());
            org.setAddress(r.address());
            org.setPlan(plan);
            int trialDays = platformSettings.getInt(PlatformSettingsService.TRIAL_DAYS, 0);
            if (trialDays > 0) {
                org.setStatus(OrganizationStatus.ACTIVE);
                org.setSubscriptionEndsAt(Instant.now().plus(trialDays, ChronoUnit.DAYS));
            } else {
                org.setStatus(OrganizationStatus.PENDING_PAYMENT);
            }
            organizations.save(org);

            AppUser u = new AppUser();
            u.setOrgId(org.getId());
            u.setEmail(r.email());
            u.setFullName(r.ownerName().trim());
            u.setPhone(r.phone());
            u.setRole(Role.OWNER);
            u.setPasswordHash(encoder.encode(r.password()));
            return users.save(u);
        });
        provisioner.provision(owner.getOrgId());
        return new AuthResponse(jwt.issue(owner), jwt.getExpirationMinutes(), me(owner.getId()));
    }

    @Transactional
    public AuthResponse login(LoginRequest r) {
        AppUser u = users.findByEmailIgnoreCase(r.email().trim())
                .filter(x -> encoder.matches(r.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect"));
        if (!u.isActive()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_DISABLED", "This account is disabled. Contact your administrator.");
        }
        u.setLastLoginAt(Instant.now());
        return new AuthResponse(jwt.issue(u), jwt.getExpirationMinutes(), me(u.getId()));
    }

    @Transactional(readOnly = true)
    public MeResponse me(UUID userId) {
        AppUser u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (u.getOrgId() == null) return new MeResponse(UserResponse.from(u), null, null);
        Organization org = organizations.findById(u.getOrgId()).orElseThrow(() -> ApiException.notFound("Organization"));
        OrganizationSummary summary = OrganizationSummary.from(org);
        SettingsResponse settings = tenantTx.call(u.getOrgId(), () -> SettingsResponse.from(orgSettings.current()));
        return new MeResponse(UserResponse.from(u), summary, settings);
    }

    @Transactional
    public void changePassword(AuthUser user, ChangePasswordRequest r) {
        AppUser u = users.findById(user.userId()).orElseThrow(() -> ApiException.notFound("User"));
        if (!encoder.matches(r.currentPassword(), u.getPasswordHash())) {
            throw ApiException.badRequest("WRONG_PASSWORD", "The current password is incorrect");
        }
        u.setPasswordHash(encoder.encode(r.newPassword()));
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
