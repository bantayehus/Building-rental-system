package com.rentease.renter;

import com.rentease.common.ApiException;
import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.lease.LeaseRepository;
import com.rentease.security.CurrentUser;
import com.rentease.user.AppUser;
import com.rentease.user.AppUserRepository;
import com.rentease.user.Role;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class RenterService {

    private final RenterRepository renters;
    private final LeaseRepository leases;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    public RenterService(RenterRepository renters, LeaseRepository leases, AppUserRepository users, PasswordEncoder encoder) {
        this.renters = renters;
        this.leases = leases;
        this.users = users;
        this.encoder = encoder;
    }

    public record RenterRequest(@NotNull RenterType renterType, @NotBlank @Size(max = 200) String fullName,
                                @NotBlank @Size(max = 50) String phone, @Email @Size(max = 200) String email,
                                @Size(max = 50) String idType, @Size(max = 100) String idNumber, @Size(max = 50) String tin,
                                @Size(max = 500) String address, @Size(max = 300) String emergencyContact,
                                @Size(max = 1000) String notes) {}

    public record PortalAccountRequest(@NotBlank @Email String email, @NotBlank @Size(min = 8, max = 100) String password) {}

    public record RenterResponse(UUID id, RenterType renterType, String fullName, String phone, String email, String idType,
                                 String idNumber, String tin, String address, String emergencyContact, String notes,
                                 long activeLeases, boolean hasPortalAccount, String portalEmail, Instant createdAt) {}

    @Transactional(readOnly = true)
    public PageResponse<RenterResponse> list(String q, int page, int size) {
        return PageResponse.of(renters.search(Pages.like(q), Pages.of(page, size, Sort.by("fullName"))), this::toResponse);
    }

    @Transactional(readOnly = true)
    public List<RenterResponse> all() {
        return renters.findAllByOrderByFullNameAsc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public RenterResponse get(UUID id) {
        return toResponse(renter(id));
    }

    @Transactional
    public RenterResponse create(RenterRequest r) {
        Renter x = new Renter();
        apply(x, r);
        return toResponse(renters.save(x));
    }

    @Transactional
    public RenterResponse update(UUID id, RenterRequest r) {
        Renter x = renter(id);
        apply(x, r);
        return toResponse(x);
    }

    @Transactional
    public void delete(UUID id) {
        Renter x = renter(id);
        if (leases.countByRenterId(id) > 0) {
            throw ApiException.conflict("RENTER_HAS_LEASES", "This renter has leases and cannot be deleted");
        }
        users.findByOrgIdAndRenterId(CurrentUser.orgId(), id).ifPresent(users::delete);
        renters.delete(x);
    }

    /** Creates or resets the renter's self-service portal login. */
    @Transactional
    public RenterResponse setPortalAccount(UUID id, PortalAccountRequest r) {
        Renter x = renter(id);
        UUID orgId = CurrentUser.orgId();
        AppUser u = users.findByOrgIdAndRenterId(orgId, id).orElse(null);
        String email = r.email().trim().toLowerCase();
        var existing = users.findByEmailIgnoreCase(email);
        if (existing.isPresent() && (u == null || !existing.get().getId().equals(u.getId()))) {
            throw ApiException.conflict("EMAIL_TAKEN", "This email is already used by another account");
        }
        if (u == null) {
            u = new AppUser();
            u.setOrgId(orgId);
            u.setRole(Role.RENTER);
            u.setRenterId(id);
        }
        u.setEmail(email);
        u.setFullName(x.getFullName());
        u.setPhone(x.getPhone());
        u.setActive(true);
        u.setPasswordHash(encoder.encode(r.password()));
        users.save(u);
        return toResponse(x);
    }

    private void apply(Renter x, RenterRequest r) {
        x.setRenterType(r.renterType());
        x.setFullName(r.fullName().trim());
        x.setPhone(r.phone().trim());
        x.setEmail(r.email());
        x.setIdType(r.idType());
        x.setIdNumber(r.idNumber());
        x.setTin(r.tin());
        x.setAddress(r.address());
        x.setEmergencyContact(r.emergencyContact());
        x.setNotes(r.notes());
    }

    public Renter renter(UUID id) {
        return renters.findById(id).orElseThrow(() -> ApiException.notFound("Renter"));
    }

    private RenterResponse toResponse(Renter x) {
        var portal = users.findByOrgIdAndRenterId(x.getOrgId(), x.getId());
        return new RenterResponse(x.getId(), x.getRenterType(), x.getFullName(), x.getPhone(), x.getEmail(), x.getIdType(),
                x.getIdNumber(), x.getTin(), x.getAddress(), x.getEmergencyContact(), x.getNotes(),
                leases.countByRenterIdAndStatus(x.getId(), com.rentease.lease.LeaseStatus.ACTIVE),
                portal.isPresent(), portal.map(AppUser::getEmail).orElse(null), x.getCreatedAt());
    }
}
