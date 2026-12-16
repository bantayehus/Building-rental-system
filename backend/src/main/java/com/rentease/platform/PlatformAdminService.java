package com.rentease.platform;

import com.rentease.common.ApiException;
import com.rentease.common.Pages;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import com.rentease.organization.OrganizationStatus;
import com.rentease.platform.SubscriptionDtos.PlanResponse;
import com.rentease.user.AppUserRepository;
import com.rentease.user.Role;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** System-owner operations: organizations, plans and platform statistics. */
@Service
public class PlatformAdminService {

    private final OrganizationRepository organizations;
    private final SubscriptionPlanRepository plans;
    private final SubscriptionPaymentRepository payments;
    private final AppUserRepository users;

    public PlatformAdminService(OrganizationRepository organizations, SubscriptionPlanRepository plans,
                                SubscriptionPaymentRepository payments, AppUserRepository users) {
        this.organizations = organizations;
        this.plans = plans;
        this.payments = payments;
        this.users = users;
    }

    public record PlanRequest(@NotBlank @Size(max = 100) String name, @Size(max = 500) String description,
                              @NotNull @DecimalMin("0") BigDecimal monthlyPrice, @NotBlank @Size(max = 10) String currency,
                              @Min(1) Integer maxBuildings, @Min(1) Integer maxUnits, @Min(1) Integer maxUsers,
                              @Size(max = 1000) String features, @NotNull Boolean active, Integer sortOrder) {}

    public record StatusRequest(@NotNull OrganizationStatus status) {}

    public record ExtendRequest(@NotNull LocalDate subscriptionEndsOn) {}

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard() {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (OrganizationStatus s : OrganizationStatus.values()) byStatus.put(s.name(), organizations.countByStatus(s));
        out.put("organizationsByStatus", byStatus);
        out.put("totalOrganizations", organizations.count());
        out.put("pendingPayments", payments.countByStatus(SubscriptionPaymentStatus.PENDING));
        out.put("totalRevenue", payments.approvedRevenueSince(null));
        Instant monthStart = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        out.put("revenueThisMonth", payments.approvedRevenueSince(monthStart));
        return out;
    }

    @Transactional(readOnly = true)
    public Page<Organization> organizations(OrganizationStatus status, String q, int page, int size) {
        return organizations.search(status, Pages.like(q), Pages.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> organizationDetail(UUID id) {
        Organization org = organizations.findById(id).orElseThrow(() -> ApiException.notFound("Organization"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("organization", SubscriptionDtos.OrganizationSummary.from(org));
        users.findFirstByOrgIdAndRoleOrderByCreatedAtAsc(id, Role.OWNER)
                .ifPresent(u -> out.put("owner", com.rentease.user.UserDtos.UserResponse.from(u)));
        out.put("payments", payments.findByOrganizationIdOrderByCreatedAtDesc(id).stream()
                .map(SubscriptionDtos.PaymentResponse::from).toList());
        return out;
    }

    @Transactional
    public Organization changeStatus(UUID id, OrganizationStatus status) {
        Organization org = organizations.findById(id).orElseThrow(() -> ApiException.notFound("Organization"));
        if (status == OrganizationStatus.ACTIVE
                && (org.getSubscriptionEndsAt() == null || !org.getSubscriptionEndsAt().isAfter(Instant.now()))) {
            throw ApiException.badRequest("NO_PAID_PERIOD",
                    "This organization has no paid period left. Approve a payment or extend the subscription first.");
        }
        if (status == OrganizationStatus.PENDING_APPROVAL) {
            throw ApiException.badRequest("INVALID_STATUS", "Pending approval is set automatically when a payment is submitted");
        }
        org.setStatus(status);
        return org;
    }

    /** Manually sets the subscription end date (for example a complimentary extension). */
    @Transactional
    public Organization extend(UUID id, LocalDate endsOn) {
        Organization org = organizations.findById(id).orElseThrow(() -> ApiException.notFound("Organization"));
        Instant end = endsOn.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        if (!end.isAfter(Instant.now())) throw ApiException.badRequest("DATE_IN_PAST", "Choose a date in the future");
        org.setSubscriptionEndsAt(end);
        if (org.getStatus() != OrganizationStatus.SUSPENDED) org.setStatus(OrganizationStatus.ACTIVE);
        return org;
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlan> plans() {
        return plans.findAllByOrderBySortOrderAscNameAsc();
    }

    @Transactional
    public SubscriptionPlan savePlan(UUID id, PlanRequest r) {
        SubscriptionPlan p;
        if (id == null) {
            if (plans.existsByNameIgnoreCase(r.name().trim())) throw ApiException.conflict("DUPLICATE_PLAN", "A plan with this name exists");
            p = new SubscriptionPlan();
        } else {
            p = plans.findById(id).orElseThrow(() -> ApiException.notFound("Plan"));
        }
        p.setName(r.name().trim());
        p.setDescription(r.description());
        p.setMonthlyPrice(r.monthlyPrice());
        p.setCurrency(r.currency().trim().toUpperCase());
        p.setMaxBuildings(r.maxBuildings());
        p.setMaxUnits(r.maxUnits());
        p.setMaxUsers(r.maxUsers());
        p.setFeatures(r.features());
        p.setActive(r.active());
        p.setSortOrder(r.sortOrder() == null ? 0 : r.sortOrder());
        return plans.save(p);
    }

    @Transactional
    public void deletePlan(UUID id) {
        SubscriptionPlan p = plans.findById(id).orElseThrow(() -> ApiException.notFound("Plan"));
        if (payments.existsByPlanId(id) || organizations.findAll().stream().anyMatch(o -> o.getPlan() != null && id.equals(o.getPlan().getId()))) {
            throw ApiException.conflict("PLAN_IN_USE", "This plan is in use. Deactivate it instead of deleting it.");
        }
        plans.delete(p);
    }

    public static List<PlanResponse> toResponses(List<SubscriptionPlan> list) {
        return list.stream().map(PlanResponse::from).toList();
    }
}
