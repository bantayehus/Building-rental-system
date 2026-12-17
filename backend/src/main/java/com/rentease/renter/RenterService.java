package com.rentease.renter;

import com.rentease.common.ApiException;
import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.lease.LeaseRepository;
import com.rentease.security.CurrentUser;
import com.rentease.setting.PlatformSettingsService;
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
    private final PlatformSettingsService platform;
    private final com.rentease.booking.EventBookingRepository bookings;

    public RenterService(RenterRepository renters, LeaseRepository leases, AppUserRepository users, PasswordEncoder encoder,
                         PlatformSettingsService platform, com.rentease.booking.EventBookingRepository bookings) {
        this.bookings = bookings;
        this.renters = renters;
        this.leases = leases;
        this.users = users;
        this.encoder = encoder;
        this.platform = platform;
    }

    public record RenterRequest(@NotNull RenterType renterType, @NotBlank @Size(max = 200) String fullName,
                                @NotBlank @Size(max = 50) String phone, @Email @Size(max = 200) String email,
                                @Size(max = 50) String idType, @Size(max = 100) String idNumber, @Size(max = 50) String tin,
                                @Size(max = 500) String address, @Size(max = 300) String emergencyContact,
                                @Size(max = 1000) String notes) {}

    /** Portal login for a renter: phone (default: the renter's phone) and password. */
    public record PortalAccountRequest(@Size(max = 50) String phone, @NotBlank @Size(min = 8, max = 100) String password) {}

    public record RenterResponse(UUID id, RenterType renterType, String fullName, String phone, String email, String idType,
                                 String idNumber, String tin, String address, String emergencyContact, String notes,
                                 long activeLeases, boolean hasPortalAccount, String portalPhone, Instant createdAt) {}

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
        users.findByOrgIdAndRenterId(CurrentUser.orgId(), id).ifPresent(u -> u.setFullName(x.getFullName()));
        return toResponse(x);
    }

    /** Creates a renter record and returns the entity (used by the rental and booking screens). */
    @Transactional
    public Renter createEntity(RenterRequest r) {
        Renter x = new Renter();
        apply(x, r);
        return renters.save(x);
    }

    @Transactional
    public void delete(UUID id) {
        Renter x = renter(id);
        if (leases.countByRenterId(id) > 0) {
            throw ApiException.conflict("RENTER_HAS_LEASES", "This renter has leases and cannot be deleted");
        }
        if (bookings.countByRenterId(id) > 0) {
            throw ApiException.conflict("RENTER_HAS_BOOKINGS", "This customer has event bookings and cannot be deleted");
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
        String phone = platform.phone(r.phone() == null || r.phone().isBlank() ? x.getPhone() : r.phone());
        var existing = users.findByPhone(phone);
        if (existing.isPresent() && (u == null || !existing.get().getId().equals(u.getId()))) {
            throw ApiException.conflict("PHONE_TAKEN", "This phone number is already used by another account");
        }
        if (u == null) {
            u = new AppUser();
            u.setOrgId(orgId);
            u.setRole(Role.RENTER);
            u.setRenterId(id);
        }
        u.setPhone(phone);
        // Login is by phone; the email is only for messages, so do not clash with another account using it.
        String email = x.getEmail();
        if (email != null) {
            var byEmail = users.findByEmailIgnoreCase(email);
            if (byEmail.isPresent() && (u.getId() == null || !byEmail.get().getId().equals(u.getId()))) email = null;
        }
        u.setEmail(email);
        u.setFullName(x.getFullName());
        u.setActive(true);
        u.setPasswordHash(encoder.encode(r.password()));
        users.save(u);
        return toResponse(x);
    }

    private void apply(Renter x, RenterRequest r) {
        x.setRenterType(r.renterType());
        x.setFullName(r.fullName().trim());
        x.setPhone(platform.phone(r.phone()));
        x.setEmail(r.email() == null || r.email().isBlank() ? null : r.email().trim());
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
                portal.isPresent(), portal.map(AppUser::getPhone).orElse(null), x.getCreatedAt());
    }
}
