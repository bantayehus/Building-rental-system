package com.rentease.maintenance;

import com.rentease.common.ApiException;
import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.property.PropertyService;
import com.rentease.property.Unit;
import com.rentease.renter.Renter;
import com.rentease.renter.RenterService;
import com.rentease.security.AuthUser;
import com.rentease.security.CurrentUser;
import com.rentease.user.AppUser;
import com.rentease.user.AppUserRepository;
import com.rentease.user.Role;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class MaintenanceService {

    private final MaintenanceRepository repo;
    private final PropertyService property;
    private final RenterService renters;
    private final AppUserRepository users;

    public MaintenanceService(MaintenanceRepository repo, PropertyService property, RenterService renters, AppUserRepository users) {
        this.repo = repo;
        this.property = property;
        this.renters = renters;
        this.users = users;
    }

    public record CreateRequest(@NotNull UUID unitId, UUID renterId, @NotBlank @Size(max = 200) String title,
                                @Size(max = 2000) String description, @Size(max = 80) String category,
                                MaintenancePriority priority) {}

    public record UpdateRequest(@NotNull MaintenanceStatus status, MaintenancePriority priority, UUID assignedToId,
                                @DecimalMin("0") BigDecimal cost, @Size(max = 2000) String resolution,
                                @Size(max = 80) String category) {}

    public record MaintenanceResponse(UUID id, UUID unitId, String unitNumber, String buildingName, UUID renterId,
                                      String renterName, String title, String description, String category,
                                      MaintenancePriority priority, MaintenanceStatus status, UUID assignedToId,
                                      String assignedToName, BigDecimal cost, String resolution, Instant resolvedAt,
                                      Instant createdAt) {
        public static MaintenanceResponse from(MaintenanceRequest m) {
            return new MaintenanceResponse(m.getId(), m.getUnit().getId(), m.getUnit().getUnitNumber(),
                    m.getUnit().getBuilding().getName(), m.getRenter() == null ? null : m.getRenter().getId(),
                    m.getRenter() == null ? null : m.getRenter().getFullName(), m.getTitle(), m.getDescription(),
                    m.getCategory(), m.getPriority(), m.getStatus(),
                    m.getAssignedTo() == null ? null : m.getAssignedTo().getId(),
                    m.getAssignedTo() == null ? null : m.getAssignedTo().getFullName(), m.getCost(), m.getResolution(),
                    m.getResolvedAt(), m.getCreatedAt());
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<MaintenanceResponse> list(MaintenanceStatus status, MaintenancePriority priority, UUID buildingId,
                                                  String q, int page, int size) {
        AuthUser me = CurrentUser.get();
        // Maintenance staff see only the requests assigned to them.
        UUID assigned = me.role() == Role.MAINTENANCE ? me.userId() : null;
        return PageResponse.of(repo.search(status, priority, buildingId, assigned, Pages.like(q),
                Pages.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), MaintenanceResponse::from);
    }

    @Transactional(readOnly = true)
    public MaintenanceResponse get(UUID id) {
        return MaintenanceResponse.from(visible(id));
    }

    @Transactional
    public MaintenanceResponse create(CreateRequest r) {
        Unit unit = property.unit(r.unitId());
        Renter renter = r.renterId() == null ? null : renters.renter(r.renterId());
        return MaintenanceResponse.from(repo.save(newRequest(unit, renter, r.title(), r.description(), r.category(), r.priority())));
    }

    /** Used by the renter portal. */
    @Transactional
    public MaintenanceRequest createForRenter(Unit unit, Renter renter, String title, String description, String category,
                                              MaintenancePriority priority) {
        return repo.save(newRequest(unit, renter, title, description, category, priority));
    }

    private MaintenanceRequest newRequest(Unit unit, Renter renter, String title, String description, String category,
                                          MaintenancePriority priority) {
        MaintenanceRequest m = new MaintenanceRequest();
        m.setUnit(unit);
        m.setRenter(renter);
        m.setTitle(title.trim());
        m.setDescription(description);
        m.setCategory(category);
        m.setPriority(priority == null ? MaintenancePriority.MEDIUM : priority);
        return m;
    }

    @Transactional
    public MaintenanceResponse update(UUID id, UpdateRequest r) {
        MaintenanceRequest m = visible(id);
        AuthUser me = CurrentUser.get();
        if (me.role() != Role.MAINTENANCE) {
            if (r.priority() != null) m.setPriority(r.priority());
            if (r.category() != null) m.setCategory(r.category());
            if (r.assignedToId() == null) {
                m.setAssignedTo(null);
            } else {
                AppUser staff = users.findByIdAndOrgId(r.assignedToId(), me.orgId())
                        .filter(u -> u.getRole() != Role.RENTER && u.isActive())
                        .orElseThrow(() -> ApiException.badRequest("INVALID_ASSIGNEE", "Choose an active staff member"));
                m.setAssignedTo(staff);
            }
        }
        MaintenanceStatus next = r.status();
        // Assigning an open request starts the work.
        if (next == MaintenanceStatus.OPEN && m.getAssignedTo() != null) next = MaintenanceStatus.IN_PROGRESS;
        m.setStatus(next);
        m.setCost(r.cost());
        m.setResolution(r.resolution());
        boolean done = next == MaintenanceStatus.RESOLVED || next == MaintenanceStatus.CLOSED;
        if (done && m.getResolvedAt() == null) m.setResolvedAt(Instant.now());
        if (!done) m.setResolvedAt(null);
        return MaintenanceResponse.from(m);
    }

    @Transactional
    public void delete(UUID id) {
        repo.delete(visible(id));
    }

    @Transactional(readOnly = true)
    public List<MaintenanceResponse> forRenter(UUID renterId) {
        return repo.findByRenterIdOrderByCreatedAtDesc(renterId).stream().map(MaintenanceResponse::from).toList();
    }

    private MaintenanceRequest visible(UUID id) {
        MaintenanceRequest m = repo.findById(id).orElseThrow(() -> ApiException.notFound("Maintenance request"));
        AuthUser me = CurrentUser.get();
        if (me.role() == Role.MAINTENANCE && (m.getAssignedTo() == null || !m.getAssignedTo().getId().equals(me.userId()))) {
            throw ApiException.notFound("Maintenance request");
        }
        return m;
    }
}
