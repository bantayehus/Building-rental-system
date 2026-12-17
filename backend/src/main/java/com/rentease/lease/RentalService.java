package com.rentease.lease;

import com.rentease.billing.Invoice;
import com.rentease.billing.InvoiceRepository;
import com.rentease.billing.BillingService;
import com.rentease.billing.InvoiceStatus;
import com.rentease.common.ApiException;
import com.rentease.common.Money;
import com.rentease.lease.LeaseDtos.*;
import com.rentease.property.PropertyService;
import com.rentease.property.Unit;
import com.rentease.renter.Renter;
import com.rentease.renter.RenterRepository;
import com.rentease.renter.RenterService;
import com.rentease.setting.OrgSettings;
import com.rentease.setting.OrgSettingsService;
import com.rentease.setting.PlatformSettingsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * "New rental" in one step: register (or pick) the renter, choose the unit/floor, agree the price and how many
 * months are paid up front, and optionally record that first payment. The lease is activated at once.
 */
@Service
public class RentalService {

    private final LeaseService leaseService;
    private final RenterService renterService;
    private final RenterRepository renters;
    private final PropertyService property;
    private final BillingService billing;
    private final InvoiceRepository invoices;
    private final OrgSettingsService settings;
    private final PlatformSettingsService platform;

    public RentalService(LeaseService leaseService, RenterService renterService, RenterRepository renters,
                         PropertyService property, BillingService billing, InvoiceRepository invoices,
                         OrgSettingsService settings, PlatformSettingsService platform) {
        this.leaseService = leaseService;
        this.renterService = renterService;
        this.renters = renters;
        this.property = property;
        this.billing = billing;
        this.invoices = invoices;
        this.settings = settings;
        this.platform = platform;
    }

    /** Works out what is paid at signing and afterwards, without saving anything. */
    @Transactional(readOnly = true)
    public RentalQuote quote(RentalRequest r) {
        LocalDate end = endDate(r);
        LeaseService.validate(r.startDate(), end, r.billingCycleMonths());
        return quote(r.monthlyRent(), r.initialMonths(), collect(r) ? deposit(r) : BigDecimal.ZERO, r.startDate(), end, r.billingCycleMonths());
    }

    RentalQuote quote(BigDecimal rent, int initialMonths, BigDecimal deposit, LocalDate start, LocalDate end, int cycle) {
        OrgSettings s = settings.current();
        BigDecimal initialRent = Money.of(rent.multiply(BigDecimal.valueOf(initialMonths)));
        LocalDate paidUntil = start.plusMonths(initialMonths).minusDays(1);
        if (paidUntil.isAfter(end)) paidUntil = end;
        BigDecimal tax = Money.percent(initialRent, s.getTaxRate());
        LocalDate next = paidUntil.plusDays(1);
        BigDecimal nextAmount = Money.of(rent.multiply(BigDecimal.valueOf(cycle)));
        nextAmount = Money.of(nextAmount.add(Money.percent(nextAmount, s.getTaxRate())));
        if (next.isAfter(end)) {
            next = null;
            nextAmount = BigDecimal.ZERO;
        }
        return new RentalQuote(Money.of(rent), initialMonths, initialRent, tax, Money.of(deposit),
                Money.of(initialRent.add(tax).add(deposit)), start, end, paidUntil, next, cycle, nextAmount,
                s.getTaxRate(), s.getCurrency());
    }

    @Transactional
    public RentalResponse create(RentalRequest r, UUID receivedBy) {
        LocalDate end = endDate(r);
        LeaseService.validate(r.startDate(), end, r.billingCycleMonths());
        if (end.isBefore(LocalDate.now())) throw ApiException.badRequest("LEASE_ENDED", "The end date has already passed");
        Unit unit = property.unit(r.unitId());
        Renter renter = renter(r);

        LeaseRequest lr = new LeaseRequest(unit.getId(), renter.getId(), r.startDate(), end, r.monthlyRent(), deposit(r),
                r.billingCycleMonths(), r.initialMonths(), collect(r), r.signedOn(), r.terms());
        LeaseResponse created = leaseService.create(lr);
        leaseService.activate(created.id());
        Lease lease = leaseService.lease(created.id());

        // Invoices of this lease, deposit first, then rent in date order.
        List<Invoice> open = invoices.findByLeaseIdAndStatusIn(lease.getId(),
                EnumSet.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE));
        List<Invoice> ordered = new ArrayList<>(open);
        ordered.sort(Comparator.comparing((Invoice i) -> i.getPeriodStart() != null)
                .thenComparing(i -> i.getPeriodStart() == null ? LocalDate.MIN : i.getPeriodStart()));

        List<PaymentLine> paid = new ArrayList<>();
        if (r.payment() != null) {
            LocalDate paidOn = r.payment().paidOn() == null ? LocalDate.now() : r.payment().paidOn();
            billing.payInOrder(ordered, r.payment().amount(), r.payment().method(), r.payment().reference(), paidOn,
                            "Paid at signing", receivedBy)
                    .forEach(p -> paid.add(new PaymentLine(p.id(), p.receiptNumber(), p.amount(), p.invoiceNumber())));
        }
        List<InvoiceLine> lines = ordered.stream()
                .map(i -> new InvoiceLine(i.getId(), i.getInvoiceNumber(), i.getTotal(), i.balance(), i.getDueDate())).toList();
        BigDecimal balance = ordered.stream().map(Invoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        RentalQuote q = quote(lease.getMonthlyRent(), lease.firstPeriodMonths(),
                lease.isCollectDeposit() ? lease.getDeposit() : BigDecimal.ZERO, lease.getStartDate(), lease.getEndDate(),
                lease.getBillingCycleMonths());
        return new RentalResponse(LeaseResponse.from(lease), q, lines, paid, Money.of(balance));
    }

    private Renter renter(RentalRequest r) {
        if (r.renterId() != null) return renterService.renter(r.renterId());
        if (r.renter() == null) throw ApiException.badRequest("RENTER_REQUIRED", "Choose a renter or enter the new renter's details");
        String phone = platform.phone(r.renter().phone());
        var existing = renters.findFirstByPhone(phone);
        if (existing.isPresent()) {
            throw ApiException.conflict("RENTER_EXISTS", "A renter with phone " + phone + " already exists: "
                    + existing.get().getFullName() + ". Choose the existing renter instead.");
        }
        return renterService.createEntity(r.renter());
    }

    private LocalDate endDate(RentalRequest r) {
        if (r.endDate() != null) return r.endDate();
        int months = r.leaseMonths() != null ? r.leaseMonths() : settings.current().getDefaultLeaseMonths();
        return r.startDate().plusMonths(months).minusDays(1);
    }

    private static boolean collect(RentalRequest r) {
        return r.collectDeposit() != null && r.collectDeposit();
    }

    private static BigDecimal deposit(RentalRequest r) {
        return r.deposit() == null ? BigDecimal.ZERO : r.deposit();
    }
}
