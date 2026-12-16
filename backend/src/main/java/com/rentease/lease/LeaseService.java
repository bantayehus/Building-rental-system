package com.rentease.lease;

import com.rentease.billing.BillingService;
import com.rentease.common.ApiException;
import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.lease.LeaseDtos.*;
import com.rentease.property.PropertyService;
import com.rentease.property.Unit;
import com.rentease.property.UnitStatus;
import com.rentease.renter.RenterService;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

@Service
public class LeaseService {

    /** Billing cycles an organization can choose, in months. */
    public static final Set<Integer> CYCLES = Set.of(1, 2, 3, 4, 6, 12);

    private final LeaseRepository leases;
    private final PropertyService property;
    private final RenterService renters;
    private final BillingService billing;

    public LeaseService(LeaseRepository leases, PropertyService property, RenterService renters, BillingService billing) {
        this.leases = leases;
        this.property = property;
        this.renters = renters;
        this.billing = billing;
    }

    @Transactional(readOnly = true)
    public PageResponse<LeaseResponse> list(LeaseStatus status, UUID renterId, UUID buildingId, String q, int page, int size) {
        var p = leases.search(status, renterId, buildingId, Pages.like(q), Pages.of(page, size, Sort.by(Sort.Direction.DESC, "startDate")));
        return PageResponse.of(p, LeaseResponse::from);
    }

    @Transactional(readOnly = true)
    public LeaseResponse get(UUID id) {
        return LeaseResponse.from(lease(id));
    }

    @Transactional
    public LeaseResponse create(LeaseRequest r) {
        validate(r);
        Unit unit = property.unit(r.unitId());
        Lease l = new Lease();
        l.setUnit(unit);
        l.setRenter(renters.renter(r.renterId()));
        apply(l, r, unit);
        return LeaseResponse.from(leases.save(l));
    }

    @Transactional
    public LeaseResponse update(UUID id, LeaseRequest r) {
        Lease l = lease(id);
        if (l.getStatus() != LeaseStatus.DRAFT) {
            throw ApiException.badRequest("LEASE_NOT_DRAFT", "Only draft leases can be edited. Renew or terminate active leases instead.");
        }
        validate(r);
        Unit unit = property.unit(r.unitId());
        l.setUnit(unit);
        l.setRenter(renters.renter(r.renterId()));
        apply(l, r, unit);
        return LeaseResponse.from(l);
    }

    @Transactional
    public void delete(UUID id) {
        Lease l = lease(id);
        if (l.getStatus() != LeaseStatus.DRAFT) {
            throw ApiException.badRequest("LEASE_NOT_DRAFT", "Only draft leases can be deleted");
        }
        leases.delete(l);
    }

    /** Activates a draft lease: the unit becomes occupied and invoices due so far are issued. */
    @Transactional
    public LeaseResponse activate(UUID id) {
        Lease l = lease(id);
        if (l.getStatus() != LeaseStatus.DRAFT) {
            throw ApiException.badRequest("LEASE_NOT_DRAFT", "Only draft leases can be activated");
        }
        if (l.getEndDate().isBefore(LocalDate.now())) {
            throw ApiException.badRequest("LEASE_ENDED", "This lease's end date has already passed");
        }
        Unit unit = l.getUnit();
        if (leases.countOverlappingActive(unit.getId(), l.getStartDate(), l.getEndDate(), l.getId()) > 0) {
            throw ApiException.conflict("UNIT_ALREADY_LEASED", "Unit " + unit.getUnitNumber() + " already has an active lease for these dates");
        }
        if (unit.getStatus() == UnitStatus.MAINTENANCE) {
            throw ApiException.conflict("UNIT_UNDER_MAINTENANCE", "The unit is marked under maintenance");
        }
        l.setStatus(LeaseStatus.ACTIVE);
        unit.setStatus(UnitStatus.OCCUPIED);
        billing.generateForLease(l, LocalDate.now());
        return LeaseResponse.from(l);
    }

    @Transactional
    public LeaseResponse terminate(UUID id, TerminateRequest r) {
        Lease l = lease(id);
        if (l.getStatus() != LeaseStatus.ACTIVE) {
            throw ApiException.badRequest("LEASE_NOT_ACTIVE", "Only active leases can be terminated");
        }
        if (r.terminationDate().isBefore(l.getStartDate())) {
            throw ApiException.badRequest("INVALID_DATE", "The termination date is before the lease start");
        }
        l.setStatus(LeaseStatus.TERMINATED);
        l.setTerminatedAt(r.terminationDate());
        if (r.reason() != null && !r.reason().isBlank()) {
            l.setTerms((l.getTerms() == null ? "" : l.getTerms() + "\n\n") + "Terminated on " + r.terminationDate() + ": " + r.reason());
        }
        l.getUnit().setStatus(UnitStatus.VACANT);
        billing.voidUnpaidAfter(l, r.terminationDate());
        return LeaseResponse.from(l);
    }

    /** Creates a draft renewal that starts the day after the current lease ends. */
    @Transactional
    public LeaseResponse renew(UUID id, RenewRequest r) {
        Lease old = lease(id);
        if (old.getStatus() != LeaseStatus.ACTIVE && old.getStatus() != LeaseStatus.EXPIRED) {
            throw ApiException.badRequest("CANNOT_RENEW", "Only active or expired leases can be renewed");
        }
        LocalDate start = old.getEndDate().plusDays(1);
        if (!r.endDate().isAfter(start)) throw ApiException.badRequest("INVALID_DATES", "The new end date must be after " + start);
        Lease l = new Lease();
        l.setUnit(old.getUnit());
        l.setRenter(old.getRenter());
        l.setStartDate(start);
        l.setEndDate(r.endDate());
        l.setMonthlyRent(r.monthlyRent() == null ? old.getMonthlyRent() : r.monthlyRent());
        l.setDeposit(old.getDeposit());
        l.setBillingCycleMonths(old.getBillingCycleMonths());
        l.setTerms(old.getTerms());
        return LeaseResponse.from(leases.save(l));
    }

    /** Daily: active leases past their end date expire and their units become vacant. */
    @Transactional
    public int expireEnded(LocalDate today) {
        var ended = leases.findActiveEndedBefore(today);
        for (Lease l : ended) {
            l.setStatus(LeaseStatus.EXPIRED);
            boolean followedByActive = leases.countOverlappingActive(l.getUnit().getId(), today, today, l.getId()) > 0;
            if (!followedByActive) l.getUnit().setStatus(UnitStatus.VACANT);
        }
        return ended.size();
    }

    private void validate(LeaseRequest r) {
        if (!r.endDate().isAfter(r.startDate())) throw ApiException.badRequest("INVALID_DATES", "The end date must be after the start date");
        if (!CYCLES.contains(r.billingCycleMonths())) {
            throw ApiException.badRequest("INVALID_CYCLE", "Billing cycle must be 1, 2, 3, 4, 6 or 12 months");
        }
    }

    private void apply(Lease l, LeaseRequest r, Unit unit) {
        l.setStartDate(r.startDate());
        l.setEndDate(r.endDate());
        l.setMonthlyRent(r.monthlyRent() == null ? unit.getMonthlyRent() : r.monthlyRent());
        l.setDeposit(r.deposit() == null ? unit.getDeposit() : r.deposit());
        l.setBillingCycleMonths(r.billingCycleMonths());
        l.setTerms(r.terms());
    }

    public Lease lease(UUID id) {
        return leases.findById(id).orElseThrow(() -> ApiException.notFound("Lease"));
    }

}
