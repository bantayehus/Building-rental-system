package com.rentease.lease;

import com.rentease.billing.BillingService;
import com.rentease.common.ApiException;
import com.rentease.common.Money;
import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.common.Templates;
import com.rentease.lease.LeaseDtos.*;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import com.rentease.property.PropertyService;
import com.rentease.property.Unit;
import com.rentease.property.UnitKind;
import com.rentease.property.UnitRepository;
import com.rentease.property.UnitStatus;
import com.rentease.renter.Renter;
import com.rentease.renter.RenterService;
import com.rentease.security.CurrentUser;
import com.rentease.setting.OrgSettings;
import com.rentease.setting.OrgSettingsService;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class LeaseService {

    /** Billing cycles an organization can choose, in months. */
    public static final Set<Integer> CYCLES = Set.of(1, 2, 3, 4, 6, 12);

    private final LeaseRepository leases;
    private final PropertyService property;
    private final UnitRepository units;
    private final RenterService renters;
    private final BillingService billing;
    private final OrgSettingsService settings;
    private final OrganizationRepository organizations;

    public LeaseService(LeaseRepository leases, PropertyService property, UnitRepository units, RenterService renters,
                        BillingService billing, OrgSettingsService settings, OrganizationRepository organizations) {
        this.leases = leases;
        this.property = property;
        this.units = units;
        this.renters = renters;
        this.billing = billing;
        this.settings = settings;
        this.organizations = organizations;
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
        validate(r.startDate(), r.endDate(), r.billingCycleMonths());
        Unit unit = property.unit(r.unitId());
        checkLeasable(unit);
        Lease l = new Lease();
        l.setUnit(unit);
        l.setRenter(renters.renter(r.renterId()));
        apply(l, r, unit);
        return LeaseResponse.from(leases.save(l));
    }

    /**
     * Drafts can be changed freely. An active lease keeps its unit, renter and start date, but the agreed rent,
     * end date, deposit, billing cycle, signing date and terms can be corrected; new rent applies to invoices
     * issued from now on.
     */
    @Transactional
    public LeaseResponse update(UUID id, LeaseRequest r) {
        Lease l = lease(id);
        switch (l.getStatus()) {
            case DRAFT -> {
                validate(r.startDate(), r.endDate(), r.billingCycleMonths());
                Unit unit = property.unit(r.unitId());
                checkLeasable(unit);
                l.setUnit(unit);
                l.setRenter(renters.renter(r.renterId()));
                apply(l, r, unit);
            }
            case ACTIVE -> {
                if (!l.getUnit().getId().equals(r.unitId()) || !l.getRenter().getId().equals(r.renterId())
                        || !l.getStartDate().equals(r.startDate())) {
                    throw ApiException.badRequest("LEASE_ACTIVE",
                            "The unit, renter and start date of an active lease cannot change. Terminate it and create a new lease instead.");
                }
                validate(r.startDate(), r.endDate(), r.billingCycleMonths());
                if (l.getInvoicedUntil() != null && r.endDate().isBefore(l.getInvoicedUntil())) {
                    throw ApiException.badRequest("INVALID_DATES", "Rent is already invoiced until " + l.getInvoicedUntil()
                            + ". Void those invoices first or choose a later end date.");
                }
                l.setEndDate(r.endDate());
                if (r.monthlyRent() != null) l.setMonthlyRent(r.monthlyRent());
                if (r.deposit() != null) l.setDeposit(r.deposit());
                l.setBillingCycleMonths(r.billingCycleMonths());
                if (r.signedOn() != null) l.setSignedOn(r.signedOn());
                l.setTerms(r.terms());
            }
            default -> throw ApiException.badRequest("LEASE_CLOSED", "An ended lease cannot be edited");
        }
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

    /** Activates a draft lease: the space becomes occupied and the first invoices are issued. */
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
        checkLeasable(unit);
        if (leases.countOverlappingActive(unit.getId(), l.getStartDate(), l.getEndDate(), l.getId()) > 0) {
            throw ApiException.conflict("UNIT_ALREADY_LEASED", "Unit " + unit.getUnitNumber() + " already has an active lease for these dates");
        }
        if (unit.getStatus() == UnitStatus.MAINTENANCE) {
            throw ApiException.conflict("UNIT_UNDER_MAINTENANCE", "The unit is marked under maintenance");
        }
        checkFloorRules(unit);
        OrgSettings s = settings.current();
        l.setStatus(LeaseStatus.ACTIVE);
        if (l.getAgreementNumber() == null) l.setAgreementNumber(s.nextAgreementNumber());
        if (l.getSignedOn() == null) l.setSignedOn(LocalDate.now());
        occupy(unit);
        billing.invoiceDeposit(l);
        billing.generateForLease(l, LocalDate.now());
        return LeaseResponse.from(l);
    }

    /** Ends the lease early: the space (and, for a whole floor, its units) becomes vacant again. */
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
        release(l.getUnit());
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

    @Transactional
    public LeaseResponse sign(UUID id, SignRequest r) {
        Lease l = lease(id);
        if (r.signedOn().isAfter(LocalDate.now())) throw ApiException.badRequest("FUTURE_DATE", "The signing date cannot be in the future");
        l.setSignedOn(r.signedOn());
        if (l.getAgreementNumber() == null) l.setAgreementNumber(settings.current().nextAgreementNumber());
        return LeaseResponse.from(l);
    }

    /** Daily: active leases past their end date expire and their spaces become vacant. */
    @Transactional
    public int expireEnded(LocalDate today) {
        var ended = leases.findActiveEndedBefore(today);
        for (Lease l : ended) {
            l.setStatus(LeaseStatus.EXPIRED);
            boolean followedByActive = leases.countOverlappingActive(l.getUnit().getId(), today, today, l.getId()) > 0;
            if (!followedByActive) release(l.getUnit());
        }
        return ended.size();
    }

    // ---------- Whole floors and event spaces ----------

    private void checkLeasable(Unit unit) {
        if (unit.getKind() == UnitKind.EVENT_SPACE) {
            throw ApiException.badRequest("EVENT_SPACE", unit.getUnitNumber() + " is an event space. Book it for an event instead of leasing it.");
        }
    }

    /** A whole floor needs every unit on it free; a unit cannot be leased while its whole floor is rented. */
    private void checkFloorRules(Unit unit) {
        var siblings = units.findByFloorIdOrderByUnitNumberAsc(unit.getFloor().getId());
        if (unit.getKind() == UnitKind.WHOLE_FLOOR) {
            var busy = siblings.stream().filter(x -> x.getKind() == UnitKind.UNIT && x.getStatus() == UnitStatus.OCCUPIED).toList();
            if (!busy.isEmpty()) {
                throw ApiException.conflict("FLOOR_PARTLY_RENTED", unit.getFloor().getName() + " cannot be rented as a whole: unit "
                        + busy.get(0).getUnitNumber() + (busy.size() > 1 ? " and " + (busy.size() - 1) + " more are" : " is") + " already rented");
            }
        } else {
            boolean floorRented = siblings.stream().anyMatch(x -> x.getKind() == UnitKind.WHOLE_FLOOR && x.getStatus() == UnitStatus.OCCUPIED);
            if (floorRented) {
                throw ApiException.conflict("FLOOR_RENTED", unit.getFloor().getName() + " is rented as a whole floor");
            }
        }
    }

    private void occupy(Unit unit) {
        unit.setStatus(UnitStatus.OCCUPIED);
        if (unit.getKind() == UnitKind.WHOLE_FLOOR) {
            units.findByFloorIdOrderByUnitNumberAsc(unit.getFloor().getId()).stream()
                    .filter(x -> x.getKind() == UnitKind.UNIT)
                    .forEach(x -> x.setStatus(UnitStatus.OCCUPIED));
        }
    }

    private void release(Unit unit) {
        unit.setStatus(UnitStatus.VACANT);
        if (unit.getKind() == UnitKind.WHOLE_FLOOR) {
            units.findByFloorIdOrderByUnitNumberAsc(unit.getFloor().getId()).stream()
                    .filter(x -> x.getKind() == UnitKind.UNIT && x.getStatus() == UnitStatus.OCCUPIED)
                    .forEach(x -> x.setStatus(UnitStatus.VACANT));
        }
    }

    // ---------- Agreement letter ----------

    @Transactional(readOnly = true)
    public AgreementResponse agreement(UUID id) {
        Lease l = lease(id);
        OrgSettings s = settings.current();
        Organization org = organizations.findById(CurrentUser.orgId()).orElseThrow(() -> ApiException.notFound("Organization"));
        Renter r = l.getRenter();
        Unit u = l.getUnit();
        int initial = l.firstPeriodMonths();
        BigDecimal rentInitial = Money.of(l.getMonthlyRent().multiply(BigDecimal.valueOf(initial)));
        BigDecimal taxInitial = Money.percent(rentInitial, s.getTaxRate());
        boolean deposit = l.isCollectDeposit() && l.getDeposit().signum() > 0;
        BigDecimal cycleAmount = Money.of(l.getMonthlyRent().multiply(BigDecimal.valueOf(l.getBillingCycleMonths())));
        cycleAmount = cycleAmount.add(Money.percent(cycleAmount, s.getTaxRate()));
        String taxNote = s.getTaxRate().signum() > 0 ? " (including " + s.getTaxRate().stripTrailingZeros().toPlainString() + "% tax)" : "";

        Map<String, Object> v = new HashMap<>();
        v.put("agreement_number", l.getAgreementNumber() == null ? "(draft)" : l.getAgreementNumber());
        v.put("signed_on", Templates.date(l.getSignedOn() == null ? LocalDate.now() : l.getSignedOn()));
        v.put("organization", org.getName());
        v.put("organization_address", nz(org.getAddress()));
        v.put("organization_phone", nz(org.getPhone()));
        v.put("renter_name", r.getFullName());
        v.put("renter_phone", r.getPhone());
        v.put("renter_id", (nz(r.getIdType()) + " " + nz(r.getIdNumber())).trim());
        v.put("renter_address", nz(r.getAddress()));
        v.put("space", spaceDescription(u));
        v.put("building", u.getBuilding().getName());
        v.put("building_address", nz(u.getBuilding().getAddress()) + (u.getBuilding().getCity() == null ? "" : ", " + u.getBuilding().getCity()));
        v.put("start_date", Templates.date(l.getStartDate()));
        v.put("end_date", Templates.date(l.getEndDate()));
        long months = ChronoUnit.MONTHS.between(l.getStartDate(), l.getEndDate().plusDays(1));
        v.put("duration", months > 0 ? Templates.months((int) months) : ChronoUnit.DAYS.between(l.getStartDate(), l.getEndDate()) + 1 + " days");
        v.put("currency", s.getCurrency());
        v.put("monthly_rent", Templates.money(l.getMonthlyRent()));
        v.put("billing_cycle", Templates.period(l.getBillingCycleMonths()));
        v.put("initial_months", Templates.months(initial));
        v.put("initial_rent", Templates.money(rentInitial.add(taxInitial)) + taxNote);
        v.put("deposit", Templates.money(l.getDeposit()));
        v.put("deposit_clause", deposit ? " and a refundable security deposit of " + s.getCurrency() + " " + Templates.money(l.getDeposit()) : "");
        v.put("initial_total", Templates.money(rentInitial.add(taxInitial).add(deposit ? l.getDeposit() : BigDecimal.ZERO)));
        v.put("cycle_amount", Templates.money(cycleAmount) + taxNote);
        v.put("due_days", s.getPaymentDueDays());
        v.put("terms", l.getTerms() == null || l.getTerms().isBlank() ? "" : "8. Other terms. " + l.getTerms().trim());
        String body = Templates.render(s.getLeaseAgreementTemplate(), v).trim();
        return new AgreementResponse(l.getId(), l.getAgreementNumber(), "Lease Agreement", body, l.getSignedOn(),
                org.getName(), r.getFullName());
    }

    static String spaceDescription(Unit u) {
        return switch (u.getKind()) {
            case WHOLE_FLOOR -> "the whole of " + u.getFloor().getName();
            case EVENT_SPACE -> u.getUnitNumber() + " (event space) on " + u.getFloor().getName();
            case UNIT -> (u.getUnitType() == null ? "unit" : u.getUnitType().toLowerCase()) + " " + u.getUnitNumber()
                    + " on " + u.getFloor().getName() + (u.getAreaSqm() == null ? "" : " (" + u.getAreaSqm().stripTrailingZeros().toPlainString() + " m²)");
        };
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    // ---------- Helpers ----------

    static void validate(LocalDate start, LocalDate end, Integer cycle) {
        if (!end.isAfter(start)) throw ApiException.badRequest("INVALID_DATES", "The end date must be after the start date");
        if (cycle == null || !CYCLES.contains(cycle)) {
            throw ApiException.badRequest("INVALID_CYCLE", "Billing cycle must be 1, 2, 3, 4, 6 or 12 months");
        }
    }

    private void apply(Lease l, LeaseRequest r, Unit unit) {
        l.setStartDate(r.startDate());
        l.setEndDate(r.endDate());
        l.setMonthlyRent(r.monthlyRent() == null ? unit.getMonthlyRent() : r.monthlyRent());
        l.setDeposit(r.deposit() == null ? unit.getDeposit() : r.deposit());
        l.setBillingCycleMonths(r.billingCycleMonths());
        l.setInitialMonths(r.initialMonths());
        l.setCollectDeposit(r.collectDeposit() != null && r.collectDeposit());
        l.setSignedOn(r.signedOn());
        l.setTerms(r.terms());
    }

    public Lease lease(UUID id) {
        return leases.findById(id).orElseThrow(() -> ApiException.notFound("Lease"));
    }

    public Lease save(Lease l) {
        return leases.save(l);
    }
}
