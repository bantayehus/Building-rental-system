package com.rentease.user;

import com.rentease.common.ApiException;
import com.rentease.contract.ContractService;
import com.rentease.organization.OnboardingService;
import com.rentease.organization.OnboardingService.OnboardRequest;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import com.rentease.platform.SubscriptionDtos.OrganizationSummary;
import com.rentease.security.AuthUser;
import com.rentease.security.JwtService;
import com.rentease.setting.OrgSettingsService;
import com.rentease.setting.OrgSettingsService.SettingsResponse;
import com.rentease.setting.PlatformSettingsService;
import com.rentease.tenancy.TenantTx;
import com.rentease.user.UserDtos.UserResponse;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Sign-in with phone number and password, optional self sign-up, and the current user's profile. */
@Service
public class AuthService {

    private final AppUserRepository users;
    private final OrganizationRepository organizations;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final PlatformSettingsService platformSettings;
    private final OrgSettingsService orgSettings;
    private final TenantTx tenantTx;
    private final OnboardingService onboarding;
    private final ContractService contracts;

    public AuthService(AppUserRepository users, OrganizationRepository organizations, PasswordEncoder encoder,
                       JwtService jwt, PlatformSettingsService platformSettings, OrgSettingsService orgSettings,
                       TenantTx tenantTx, OnboardingService onboarding, ContractService contracts) {
        this.users = users;
        this.organizations = organizations;
        this.encoder = encoder;
        this.jwt = jwt;
        this.platformSettings = platformSettings;
        this.orgSettings = orgSettings;
        this.tenantTx = tenantTx;
        this.onboarding = onboarding;
        this.contracts = contracts;
    }

    /** Self sign-up (only when the system owner allows it). The owner accepts the contract online. */
    public record RegisterRequest(@NotBlank @Size(max = 200) String organizationName,
                                  @NotBlank @Size(max = 200) String ownerName,
                                  @NotBlank @Size(max = 50) String phone,
                                  @Email @Size(max = 200) String email,
                                  @Size(max = 500) String address,
                                  @NotBlank @Size(min = 8, max = 100) String password,
                                  @NotNull UUID planId,
                                  @Min(1) @Max(60) Integer billingPeriodMonths,
                                  @NotNull(message = "You must accept the agreement") @AssertTrue(message = "You must accept the agreement") Boolean acceptTerms) {}

    public record LoginRequest(@NotBlank String phone, @NotBlank String password) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 100) String newPassword) {}

    public record MeResponse(UserResponse user, OrganizationSummary organization, SettingsResponse settings) {}

    public record AuthResponse(String token, long expiresInMinutes, MeResponse me) {}

    public AuthResponse register(RegisterRequest r) {
        if (!platformSettings.getBool(PlatformSettingsService.SELF_SERVICE, false)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "REGISTRATION_CLOSED",
                    "New building owners are registered by the system owner. Please contact support.");
        }
        int period = r.billingPeriodMonths() == null ? 1 : r.billingPeriodMonths();
        if (!platformSettings.allowedMonths().contains(period)) {
            throw ApiException.badRequest("INVALID_MONTHS", "Choose one of these billing periods: " + platformSettings.allowedMonths() + " months");
        }
        Organization org = onboarding.onboard(new OnboardRequest(r.organizationName(), r.ownerName(), r.phone(), r.email(),
                r.address(), null, r.password(), r.planId(), null, null, null, null, period, LocalDate.now(), null, null, null));
        contracts.sign(org.getId(), new ContractService.SignRequest(LocalDate.now(), r.ownerName(), null), true);
        contracts.share(org.getId());
        AppUser owner = users.findFirstByOrgIdAndRoleOrderByCreatedAtAsc(org.getId(), Role.OWNER).orElseThrow();
        return new AuthResponse(jwt.issue(owner), jwt.getExpirationMinutes(), me(owner.getId()));
    }

    @Transactional
    public AuthResponse login(LoginRequest r) {
        String phone = com.rentease.common.Phones.normalize(r.phone(), platformSettings.countryCode());
        AppUser u = (phone == null ? java.util.Optional.<AppUser>empty() : users.findByPhone(phone))
                .filter(x -> encoder.matches(r.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Phone number or password is incorrect"));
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
        SettingsResponse settings = tenantTx.call(u.getOrgId(), () -> SettingsResponse.from(orgSettings.current()));
        return new MeResponse(UserResponse.from(u), OrganizationSummary.from(org), settings);
    }

    @Transactional
    public void changePassword(AuthUser user, ChangePasswordRequest r) {
        AppUser u = users.findById(user.userId()).orElseThrow(() -> ApiException.notFound("User"));
        if (!encoder.matches(r.currentPassword(), u.getPasswordHash())) {
            throw ApiException.badRequest("WRONG_PASSWORD", "The current password is incorrect");
        }
        u.setPasswordHash(encoder.encode(r.newPassword()));
    }
}
