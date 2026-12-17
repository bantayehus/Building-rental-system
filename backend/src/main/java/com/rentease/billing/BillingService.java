package com.rentease.billing;

import com.rentease.billing.BillingDtos.*;
import com.rentease.common.ApiException;
import com.rentease.common.Money;
import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.lease.Lease;
import com.rentease.lease.LeaseRepository;
import com.rentease.lease.LeaseStatus;
import com.rentease.renter.Renter;
import com.rentease.renter.RenterRepository;
import com.rentease.setting.LateFeeType;
import com.rentease.setting.OrgSettings;
import com.rentease.setting.OrgSettingsService;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** Invoices, rent payments and late fees. Amounts follow the organization's settings. */
@Service
public class BillingService {

    private static final EnumSet<InvoiceStatus> OPEN = EnumSet.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE);
    private static final int MAX_PERIODS_PER_RUN = 120;

    private final InvoiceRepository invoices;
    private final RentPaymentRepository payments;
    private final LeaseRepository leases;
    private final RenterRepository renters;
    private final OrgSettingsService settings;

    public BillingService(InvoiceRepository invoices, RentPaymentRepository payments, LeaseRepository leases,
                          RenterRepository renters, OrgSettingsService settings) {
        this.invoices = invoices;
        this.payments = payments;
        this.leases = leases;
        this.renters = renters;
        this.settings = settings;
    }

    // ---------- Generation ----------

    /** Issues every invoice due up to {@code asOf} for all active leases. Safe to run repeatedly. */
    @Transactional
    public GenerateResult generateDue(LocalDate asOf) {
        List<String> numbers = new ArrayList<>();
        List<Lease> active = leases.findByStatus(LeaseStatus.ACTIVE);
        for (Lease l : active) numbers.addAll(generateForLease(l, asOf));
        return new GenerateResult(numbers.size(), active.size(), numbers);
    }

    /**
     * Issues invoices for each billing period of the lease that starts on or before {@code asOf} plus the
     * organization's lead days, so renters receive the invoice (and reminders) before the period starts.
     * The first period covers the months paid in advance at signing; later periods follow the billing cycle.
     */
    @Transactional
    public List<String> generateForLease(Lease l, LocalDate asOf) {
        List<String> created = new ArrayList<>();
        if (l.getStatus() != LeaseStatus.ACTIVE) return created;
        OrgSettings s = settings.current();
        LocalDate horizon = asOf.plusDays(Math.max(0, s.getInvoiceLeadDays()));
        boolean first = l.getInvoicedUntil() == null;
        LocalDate next = first ? l.getStartDate() : l.getInvoicedUntil().plusDays(1);
        int guard = 0;
        while (!next.isAfter(horizon) && !next.isAfter(l.getEndDate()) && guard++ < MAX_PERIODS_PER_RUN) {
            int months = first ? l.firstPeriodMonths() : l.getBillingCycleMonths();
            LocalDate fullEnd = next.plusMonths(months).minusDays(1);
            LocalDate periodEnd = fullEnd.isAfter(l.getEndDate()) ? l.getEndDate() : fullEnd;
            BigDecimal amount = l.getMonthlyRent().multiply(BigDecimal.valueOf(months));
            if (periodEnd.isBefore(fullEnd)) {
                // Last, shorter period: charge for the days actually covered.
                long days = ChronoUnit.DAYS.between(next, periodEnd) + 1;
                long fullDays = ChronoUnit.DAYS.between(next, fullEnd) + 1;
                amount = amount.multiply(BigDecimal.valueOf(days)).divide(BigDecimal.valueOf(fullDays), 2, RoundingMode.HALF_UP);
            }
            Invoice inv = new Invoice();
            inv.setLease(l);
            inv.setRenter(l.getRenter());
            inv.setInvoiceNumber(s.nextInvoiceNumber());
            inv.setPeriodStart(next);
            inv.setPeriodEnd(periodEnd);
            inv.setIssueDate(LocalDate.now());
            // Rent paid in advance at signing is due on the start date; other periods get the usual due days.
            inv.setDueDate(first && l.getInitialMonths() != null ? next : next.plusDays(s.getPaymentDueDays()));
            String label = first && months > 1 && l.getInitialMonths() != null ? "Rent paid in advance (" + months + " months)" : "Rent";
            inv.getItems().add(new InvoiceItem(label + " - " + l.getUnit().getBuilding().getName() + ", "
                    + spaceName(l) + " (" + next + " to " + periodEnd + ")", Money.of(amount)));
            setTotals(inv, s, true);
            invoices.save(inv);
            created.add(inv.getInvoiceNumber());
            l.setInvoicedUntil(periodEnd);
            next = periodEnd.plusDays(1);
            first = false;
        }
        return created;
    }

    private static String spaceName(Lease l) {
        return switch (l.getUnit().getKind()) {
            case WHOLE_FLOOR -> l.getUnit().getFloor().getName() + " (whole floor)";
            default -> "unit " + l.getUnit().getUnitNumber();
        };
    }

    /** The deposit is billed once, on its own untaxed invoice due on the start date. */
    @Transactional
    public Invoice invoiceDeposit(Lease l) {
        if (!l.isCollectDeposit() || l.isDepositInvoiced() || l.getDeposit() == null || l.getDeposit().signum() <= 0) return null;
        OrgSettings s = settings.current();
        Invoice inv = new Invoice();
        inv.setLease(l);
        inv.setRenter(l.getRenter());
        inv.setInvoiceNumber(s.nextInvoiceNumber());
        inv.setIssueDate(LocalDate.now());
        inv.setDueDate(l.getStartDate());
        inv.getItems().add(new InvoiceItem("Security deposit - " + l.getUnit().getBuilding().getName() + ", " + spaceName(l),
                Money.of(l.getDeposit())));
        setTotals(inv, s, false);
        invoices.save(inv);
        l.setDepositInvoiced(true);
        return inv;
    }

    /** An invoice not tied to a lease, e.g. for an event booking. */
    @Transactional
    public Invoice createSimpleInvoice(Renter renter, String description, BigDecimal amount, LocalDate dueDate,
                                       boolean applyTax, String notes) {
        OrgSettings s = settings.current();
        Invoice inv = new Invoice();
        inv.setRenter(renter);
        inv.setInvoiceNumber(s.nextInvoiceNumber());
        inv.setIssueDate(LocalDate.now());
        inv.setDueDate(dueDate);
        inv.setNotes(notes);
        inv.getItems().add(new InvoiceItem(description, Money.of(amount)));
        setTotals(inv, s, applyTax);
        return invoices.save(inv);
    }

    /** Updates the only line of an unpaid single-line invoice (used when a booking price changes). */
    @Transactional
    public void repriceSimpleInvoice(Invoice inv, String description, BigDecimal amount, LocalDate dueDate, boolean applyTax) {
        if (inv.getPaidAmount().signum() > 0) {
            boolean samePrice = inv.getItems().size() == 1
                    && inv.getItems().get(0).getAmount().compareTo(Money.of(amount)) == 0
                    && (inv.getTaxAmount().signum() > 0) == (applyTax && settings.current().getTaxRate().signum() > 0);
            if (!samePrice) {
                throw ApiException.badRequest("INVOICE_HAS_PAYMENTS", "The invoice already has payments; reverse them first to change the price");
            }
            // Price unchanged: keep the amounts and payments, only refresh the wording and due date.
            InvoiceItem item = inv.getItems().get(0);
            inv.getItems().clear();
            inv.getItems().add(new InvoiceItem(description, item.getAmount()));
            inv.setDueDate(dueDate);
            inv.refreshStatus();
            return;
        }
        inv.getItems().clear();
        inv.getItems().add(new InvoiceItem(description, Money.of(amount)));
        inv.setDueDate(dueDate);
        setTotals(inv, settings.current(), applyTax);
        inv.refreshStatus();
    }

    /**
     * Records one amount received against several invoices in order (e.g. deposit first, then rent),
     * issuing one receipt per invoice. Returns the payments created.
     */
    @Transactional
    public List<PaymentResponse> payInOrder(List<Invoice> targets, BigDecimal total, String method, String reference,
                                            LocalDate paidOn, String notes, UUID receivedBy) {
        BigDecimal remaining = Money.of(total);
        BigDecimal open = targets.stream().map(Invoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (remaining.compareTo(open) > 0) {
            throw ApiException.badRequest("OVERPAYMENT", "The amount is more than the total due of " + Money.of(open));
        }
        List<PaymentResponse> out = new ArrayList<>();
        for (Invoice inv : targets) {
            if (remaining.signum() <= 0) break;
            BigDecimal part = remaining.min(inv.balance());
            if (part.signum() <= 0) continue;
            out.add(recordPayment(new PaymentRequest(inv.getId(), part, method, reference, paidOn, notes), receivedBy));
            remaining = remaining.subtract(part);
        }
        return out;
    }

    @Transactional
    public InvoiceResponse createManual(ManualInvoiceRequest r) {
        Renter renter = renters.findById(r.renterId()).orElseThrow(() -> ApiException.notFound("Renter"));
        Lease lease = null;
        if (r.leaseId() != null) {
            lease = leases.findById(r.leaseId()).orElseThrow(() -> ApiException.notFound("Lease"));
            if (!lease.getRenter().getId().equals(renter.getId())) {
                throw ApiException.badRequest("LEASE_RENTER_MISMATCH", "This lease belongs to another renter");
            }
        }
        OrgSettings s = settings.current();
        Invoice inv = new Invoice();
        inv.setRenter(renter);
        inv.setLease(lease);
        inv.setInvoiceNumber(s.nextInvoiceNumber());
        inv.setIssueDate(LocalDate.now());
        inv.setDueDate(r.dueDate());
        inv.setNotes(r.notes());
        r.items().forEach(i -> inv.getItems().add(new InvoiceItem(i.description().trim(), Money.of(i.amount()))));
        setTotals(inv, s, r.applyTax() == null || r.applyTax());
        invoices.save(inv);
        return InvoiceResponse.from(inv, List.of());
    }

    private void setTotals(Invoice inv, OrgSettings s, boolean applyTax) {
        BigDecimal subtotal = inv.getItems().stream().map(InvoiceItem::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        inv.setSubtotal(Money.of(subtotal));
        inv.setTaxAmount(applyTax ? Money.percent(subtotal, s.getTaxRate()) : Money.of(BigDecimal.ZERO));
        inv.setTotal(Money.of(inv.getSubtotal().add(inv.getTaxAmount()).add(inv.getLateFee())));
    }

    // ---------- Overdue and late fees ----------

    /** Marks unpaid invoices past due (plus grace days) as OVERDUE and adds the late fee once. */
    @Transactional
    public int applyOverdue(LocalDate today) {
        OrgSettings s = settings.current();
        LocalDate cutoff = today.minusDays(s.getGraceDays());
        int changed = 0;
        for (Invoice inv : invoices.findByStatusInAndDueDateBefore(EnumSet.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE), cutoff)) {
            if (inv.getStatus() != InvoiceStatus.OVERDUE) {
                inv.setStatus(InvoiceStatus.OVERDUE);
                changed++;
            }
            if (inv.getLateFee().signum() == 0 && s.getLateFeeType() != LateFeeType.NONE) {
                BigDecimal fee = s.getLateFeeType() == LateFeeType.FIXED
                        ? Money.of(s.getLateFeeValue())
                        : Money.percent(inv.getSubtotal().add(inv.getTaxAmount()), s.getLateFeeValue());
                if (fee.signum() > 0) {
                    inv.setLateFee(fee);
                    inv.getItems().add(new InvoiceItem("Late fee", fee));
                    inv.setTotal(Money.of(inv.getTotal().add(fee)));
                }
            }
        }
        return changed;
    }

    // ---------- Void ----------

    @Transactional
    public InvoiceResponse voidInvoice(UUID id, String reason) {
        Invoice inv = invoice(id);
        if (inv.getStatus() == InvoiceStatus.VOID) throw ApiException.badRequest("ALREADY_VOID", "This invoice is already void");
        if (inv.getPaidAmount().signum() > 0) {
            throw ApiException.badRequest("INVOICE_HAS_PAYMENTS", "Reverse the payments on this invoice before voiding it");
        }
        inv.setStatus(InvoiceStatus.VOID);
        inv.setNotes(((inv.getNotes() == null ? "" : inv.getNotes() + "\n") + "Voided: " + (reason == null ? "" : reason)).trim());
        rewindLease(inv);
        return InvoiceResponse.from(inv, List.of());
    }

    /** After termination, unpaid invoices for periods starting after the termination date are voided. */
    @Transactional
    public void voidUnpaidAfter(Lease l, LocalDate date) {
        for (Invoice inv : invoices.findByLeaseIdAndStatusIn(l.getId(), OPEN)) {
            if (inv.getPeriodStart() != null && inv.getPeriodStart().isAfter(date) && inv.getPaidAmount().signum() == 0) {
                inv.setStatus(InvoiceStatus.VOID);
                inv.setNotes("Voided: lease terminated on " + date);
            }
        }
    }

    /** If the voided invoice was the latest period of its lease, the lease can be billed for it again. */
    private void rewindLease(Invoice inv) {
        Lease l = inv.getLease();
        if (l != null && inv.getPeriodStart() != null && inv.getPeriodEnd() != null
                && inv.getPeriodEnd().equals(l.getInvoicedUntil())) {
            l.setInvoicedUntil(inv.getPeriodStart().minusDays(1).isBefore(l.getStartDate()) ? null : inv.getPeriodStart().minusDays(1));
        }
    }

    // ---------- Payments ----------

    @Transactional
    public PaymentResponse recordPayment(PaymentRequest r, UUID receivedBy) {
        Invoice inv = invoice(r.invoiceId());
        if (inv.getStatus() == InvoiceStatus.VOID || inv.getStatus() == InvoiceStatus.PAID) {
            throw ApiException.badRequest("INVOICE_CLOSED", "This invoice is " + inv.getStatus().name().toLowerCase());
        }
        BigDecimal amount = Money.of(r.amount());
        if (amount.compareTo(inv.balance()) > 0) {
            throw ApiException.badRequest("OVERPAYMENT", "The amount is more than the balance of " + inv.balance());
        }
        if (r.paidOn().isAfter(LocalDate.now())) throw ApiException.badRequest("FUTURE_DATE", "The payment date cannot be in the future");
        OrgSettings s = settings.current();
        RentPayment p = new RentPayment();
        p.setInvoice(inv);
        p.setRenter(inv.getRenter());
        p.setReceiptNumber(s.nextReceiptNumber());
        p.setAmount(amount);
        p.setMethod(r.method().trim());
        p.setReference(r.reference());
        p.setPaidOn(r.paidOn());
        p.setNotes(r.notes());
        p.setReceivedBy(receivedBy);
        payments.save(p);
        inv.setPaidAmount(Money.of(inv.getPaidAmount().add(amount)));
        inv.refreshStatus();
        return PaymentResponse.from(p);
    }

    @Transactional
    public void reversePayment(UUID paymentId) {
        RentPayment p = payments.findById(paymentId).orElseThrow(() -> ApiException.notFound("Payment"));
        Invoice inv = p.getInvoice();
        inv.setPaidAmount(Money.of(inv.getPaidAmount().subtract(p.getAmount())));
        inv.refreshStatus();
        payments.delete(p);
    }

    // ---------- Queries ----------

    @Transactional(readOnly = true)
    public PageResponse<InvoiceResponse> listInvoices(InvoiceStatus status, UUID renterId, UUID leaseId, UUID buildingId,
                                                      LocalDate from, LocalDate to, String q, int page, int size) {
        var p = invoices.search(status, renterId, leaseId, buildingId, from, to, Pages.like(q),
                Pages.of(page, size, Sort.by(Sort.Direction.DESC, "issueDate").and(Sort.by(Sort.Direction.DESC, "invoiceNumber"))));
        return PageResponse.of(p, i -> InvoiceResponse.from(i, null));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(UUID id) {
        Invoice inv = invoice(id);
        return InvoiceResponse.from(inv, payments.findByInvoiceIdOrderByPaidOnAsc(id).stream().map(PaymentResponse::from).toList());
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> listPayments(UUID renterId, LocalDate from, LocalDate to, String q, int page, int size) {
        var p = payments.search(renterId, from, to, Pages.like(q), Pages.of(page, size, Sort.by(Sort.Direction.DESC, "paidOn").and(Sort.by(Sort.Direction.DESC, "receiptNumber"))));
        return PageResponse.of(p, PaymentResponse::from);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID id) {
        return PaymentResponse.from(payments.findById(id).orElseThrow(() -> ApiException.notFound("Payment")));
    }

    public Invoice invoice(UUID id) {
        return invoices.findById(id).orElseThrow(() -> ApiException.notFound("Invoice"));
    }
}
