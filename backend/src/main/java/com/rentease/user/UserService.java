package com.rentease.user;

import com.rentease.common.ApiException;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import com.rentease.user.UserDtos.CreateUserRequest;
import com.rentease.user.UserDtos.UpdateUserRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Staff accounts of an organization, managed by its owner. */
@Service
public class UserService {

    private static final Set<Role> STAFF_ROLES = EnumSet.of(Role.MANAGER, Role.ACCOUNTANT, Role.MAINTENANCE);

    private final AppUserRepository users;
    private final OrganizationRepository organizations;
    private final PasswordEncoder encoder;
    private final com.rentease.setting.PlatformSettingsService platform;

    public UserService(AppUserRepository users, OrganizationRepository organizations, PasswordEncoder encoder,
                       com.rentease.setting.PlatformSettingsService platform) {
        this.users = users;
        this.organizations = organizations;
        this.encoder = encoder;
        this.platform = platform;
    }

    @Transactional(readOnly = true)
    public List<AppUser> list(UUID orgId) {
        return users.findByOrgIdOrderByFullNameAsc(orgId);
    }

    @Transactional
    public AppUser create(UUID orgId, CreateUserRequest r) {
        if (!STAFF_ROLES.contains(r.role())) {
            throw ApiException.badRequest("INVALID_ROLE", "Staff can be Manager, Accountant or Maintenance");
        }
        checkSeatLimit(orgId);
        String phone = platform.phone(r.phone());
        if (users.existsByPhone(phone)) {
            throw ApiException.conflict("PHONE_TAKEN", "This phone number is already used by another account");
        }
        AppUser u = new AppUser();
        u.setOrgId(orgId);
        u.setEmail(r.email());
        u.setFullName(r.fullName().trim());
        u.setPhone(phone);
        u.setRole(r.role());
        u.setPasswordHash(encoder.encode(r.password()));
        return users.save(u);
    }

    @Transactional
    public AppUser update(UUID orgId, UUID id, UUID actingUserId, UpdateUserRequest r) {
        AppUser u = users.findByIdAndOrgId(id, orgId).orElseThrow(() -> ApiException.notFound("User"));
        if (u.getRole() == Role.OWNER || u.getRole() == Role.RENTER) {
            throw ApiException.badRequest("NOT_EDITABLE", "Owner and renter accounts cannot be edited here");
        }
        if (!STAFF_ROLES.contains(r.role())) {
            throw ApiException.badRequest("INVALID_ROLE", "Staff can be Manager, Accountant or Maintenance");
        }
        if (id.equals(actingUserId) && !r.active()) {
            throw ApiException.badRequest("CANNOT_DEACTIVATE_SELF", "You cannot deactivate your own account");
        }
        if (!u.isActive() && r.active()) checkSeatLimit(orgId);
        String phone = platform.phone(r.phone());
        if (users.existsByPhoneAndIdNot(phone, id)) {
            throw ApiException.conflict("PHONE_TAKEN", "This phone number is already used by another account");
        }
        u.setFullName(r.fullName().trim());
        u.setPhone(phone);
        u.setEmail(r.email());
        u.setRole(r.role());
        u.setActive(r.active());
        if (r.password() != null && !r.password().isBlank()) u.setPasswordHash(encoder.encode(r.password()));
        return u;
    }

    private void checkSeatLimit(UUID orgId) {
        Organization org = organizations.findById(orgId).orElseThrow(() -> ApiException.notFound("Organization"));
        Integer max = org.getPlan() == null ? null : org.getPlan().getMaxUsers();
        if (max != null && users.countByOrgIdAndRoleNotAndActiveTrue(orgId, Role.RENTER) >= max) {
            throw ApiException.conflict("PLAN_LIMIT_REACHED",
                    "Your plan allows " + max + " staff accounts (owner included). Upgrade your plan to add more.");
        }
    }
}
