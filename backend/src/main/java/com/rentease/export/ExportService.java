package com.rentease.export;

import com.rentease.billing.*;
import com.rentease.booking.BookingStatus;
import com.rentease.booking.EventBooking;
import com.rentease.booking.EventBookingRepository;
import com.rentease.common.ApiException;
import com.rentease.dashboard.CollectionReportService;
import com.rentease.dashboard.CollectionReportService.CollectionStatus;
import com.rentease.dashboard.DashboardService;
import com.rentease.expense.Expense;
import com.rentease.expense.ExpenseRepository;
import com.rentease.lease.Lease;
import com.rentease.lease.LeaseRepository;
import com.rentease.lease.LeaseStatus;
import com.rentease.property.*;
import com.rentease.renter.Renter;
import com.rentease.renter.RenterRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * Builds every downloadable report. Filters: building, status (e.g. rented / not rented units),
 * space kind, date range and month, so the owner can export exactly the list needed.
 */
@Service
public class ExportService {

    public enum Type { UNITS, LEASES, RENTERS, INVOICES, PAYMENTS, COLLECTION, ARREARS, EXPENSES, BOOKINGS, INCOME, RENT_ROLL }

    public record Filters(UUID buildingId, String status, UnitKind kind, LocalDate from, LocalDate to, String month) {}

    private final UnitRepository units;
    private final BuildingRepository buildings;
    private final LeaseRepository leases;
    private final RenterRepository renters;
    private final InvoiceRepository invoices;
    private final RentPaymentRepository payments;
    private final ExpenseRepository expenses;
    private final EventBookingRepository bookings;
    private final CollectionReportService collection;
    private final DashboardService dashboard;

    public ExportService(UnitRepository units, BuildingRepository buildings, LeaseRepository leases, RenterRepository renters,
                         InvoiceRepository invoices, RentPaymentRepository payments, ExpenseRepository expenses,
                         EventBookingRepository bookings, CollectionReportService collection, DashboardService dashboard) {
        this.units = units;
        this.buildings = buildings;
        this.leases = leases;
        this.renters = renters;
        this.invoices = invoices;
        this.payments = payments;
        this.expenses = expenses;
        this.bookings = bookings;
        this.collection = collection;
        this.dashboard = dashboard;
    }

    @Transactional(readOnly = true)
    public Table build(Type type, Filters f) {
        return switch (type) {
            case UNITS -> units(f);
            case LEASES -> leases(f);
            case RENTERS -> renters();
            case INVOICES -> invoices(f);
            case PAYMENTS -> payments(f);
            case COLLECTION -> collection(f);
            case ARREARS -> arrears(f);
            case EXPENSES -> expenses(f);
            case BOOKINGS -> bookings(f);
            case INCOME -> income(f);
            case RENT_ROLL -> rentRoll(f);
        };
    }

    private String scope(Filters f) {
        if (f.buildingId() == null) return "All buildings";
        return buildings.findById(f.buildingId()).map(Building::getName).orElseThrow(() -> ApiException.notFound("Building"));
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String v) {
        if (v == null || v.isBlank()) return null;
        try {
            return Enum.valueOf(type, v.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_FILTER", "Unknown status: " + v);
        }
    }

    private Table units(Filters f) {
        // RENTED and NOT_RENTED are friendly aliases for OCCUPIED and "anything but occupied".
        String st = f.status() == null ? "" : f.status().trim().toUpperCase();
        UnitStatus status = switch (st) {
            case "", "NOT_RENTED" -> null;
            case "RENTED" -> UnitStatus.OCCUPIED;
            default -> parse(UnitStatus.class, st);
        };
        String label = switch (st) {
            case "RENTED", "OCCUPIED" -> "Rented units";
            case "NOT_RENTED" -> "Units not rented";
            case "" -> "All units";
            default -> "Units - " + st.toLowerCase();
        };
        Table t = new Table(label + " - " + scope(f), List.of("Building", "Floor", "Unit", "Type", "Kind", "Area (m²)",
                "Monthly rent", "Event price", "Charged per", "Capacity", "Status", "Current renter", "Renter phone", "Lease ends"));
        Map<UUID, Lease> active = new HashMap<>();
        leases.findByStatus(LeaseStatus.ACTIVE).forEach(l -> active.put(l.getUnit().getId(), l));
        for (Unit u : units.findForExport(f.buildingId(), status, f.kind())) {
            if (st.equals("NOT_RENTED") && (u.getStatus() == UnitStatus.OCCUPIED || u.getKind() == UnitKind.EVENT_SPACE)) continue;
            Lease l = active.get(u.getId());
            t.add(u.getBuilding().getName(), u.getFloor().getName(), u.getUnitNumber(), u.getUnitType(), kind(u.getKind()),
                    u.getAreaSqm(), u.getKind() == UnitKind.EVENT_SPACE ? null : u.getMonthlyRent(), u.getEventPrice(),
                    u.getEventPriceUnit() == null ? null : u.getEventPriceUnit().label(), u.getCapacity(),
                    status(u.getStatus().name()), l == null ? null : l.getRenter().getFullName(),
                    l == null ? null : l.getRenter().getPhone(), l == null ? null : l.getEndDate());
        }
        return t;
    }

    private Table leases(Filters f) {
        LeaseStatus status = parse(LeaseStatus.class, f.status());
        Table t = new Table((status == null ? "Leases" : status(status.name()) + " leases") + " - " + scope(f),
                List.of("Agreement", "Building", "Floor", "Unit", "Renter", "Phone", "Start", "End", "Monthly rent",
                        "Paid every (months)", "Paid at signing (months)", "Deposit", "Status", "Paid until"));
        for (Lease l : leases.findForExport(status, f.buildingId())) {
            t.add(l.getAgreementNumber(), l.getUnit().getBuilding().getName(), l.getUnit().getFloor().getName(),
                    l.getUnit().getKind() == UnitKind.WHOLE_FLOOR ? "Whole floor" : l.getUnit().getUnitNumber(),
                    l.getRenter().getFullName(), l.getRenter().getPhone(), l.getStartDate(), l.getEndDate(),
                    l.getMonthlyRent(), l.getBillingCycleMonths(), l.getInitialMonths(), l.getDeposit(),
                    status(l.getStatus().name()), l.getInvoicedUntil());
        }
        return t;
    }

    private Table renters() {
        Table t = new Table("Renters", List.of("Name", "Type", "Phone", "Email", "ID type", "ID number", "TIN", "Address",
                "Active leases", "Balance"));
        for (Renter r : renters.findAllByOrderByFullNameAsc()) {
            t.add(r.getFullName(), status(r.getRenterType().name()), r.getPhone(), r.getEmail(), r.getIdType(), r.getIdNumber(),
                    r.getTin(), r.getAddress(), leases.countByRenterIdAndStatus(r.getId(), LeaseStatus.ACTIVE),
                    invoices.sumOutstandingForRenter(r.getId()));
        }
        return t;
    }

    private Table invoices(Filters f) {
        InvoiceStatus status = parse(InvoiceStatus.class, f.status());
        Table t = new Table("Invoices - " + scope(f) + range(f), List.of("Invoice", "Issued", "Due", "Renter", "Phone",
                "Building", "Unit", "Period from", "Period to", "Subtotal", "Tax", "Late fee", "Total", "Paid", "Balance", "Status"));
        for (Invoice i : invoices.findForExport(status, f.buildingId(), f.from(), f.to())) {
            var l = i.getLease();
            t.add(i.getInvoiceNumber(), i.getIssueDate(), i.getDueDate(), i.getRenter().getFullName(), i.getRenter().getPhone(),
                    l == null ? null : l.getUnit().getBuilding().getName(), l == null ? null : l.getUnit().getUnitNumber(),
                    i.getPeriodStart(), i.getPeriodEnd(), i.getSubtotal(), i.getTaxAmount(), i.getLateFee(), i.getTotal(),
                    i.getPaidAmount(), i.balance(), status(i.getStatus().name()));
        }
        return t;
    }

    private Table payments(Filters f) {
        Table t = new Table("Payments received" + range(f), List.of("Receipt", "Date", "Renter", "Phone", "Invoice",
                "Building", "Unit", "Amount", "Method", "Reference"));
        for (RentPayment p : payments.findForExport(f.from(), f.to())) {
            var l = p.getInvoice().getLease();
            if (f.buildingId() != null && (l == null || !l.getUnit().getBuilding().getId().equals(f.buildingId()))) continue;
            t.add(p.getReceiptNumber(), p.getPaidOn(), p.getRenter().getFullName(), p.getRenter().getPhone(),
                    p.getInvoice().getInvoiceNumber(), l == null ? null : l.getUnit().getBuilding().getName(),
                    l == null ? null : l.getUnit().getUnitNumber(), p.getAmount(), p.getMethod(), p.getReference());
        }
        return t;
    }

    private Table collection(Filters f) {
        YearMonth m = f.month() == null || f.month().isBlank() ? YearMonth.now() : YearMonth.parse(f.month());
        CollectionStatus only = parse(CollectionStatus.class, f.status());
        var report = collection.report(m, f.buildingId(), only);
        Table t = new Table("Rent collection " + m + " - " + scope(f), List.of("Renter", "Phone", "Building", "Floor", "Unit",
                "Monthly rent", "Due for month", "Paid in month", "Balance", "Paid until", "Invoices", "Status"));
        for (var r : report.rows()) {
            t.add(r.renter(), r.phone(), r.building(), r.floor(), r.unit(), r.monthlyRent(), r.dueForMonth(), r.paidInMonth(),
                    r.balance(), r.paidUntil(), String.join(" ", r.invoices()), status(r.status().name()));
        }
        t.add("Total", null, null, null, null, null, report.totalDue(), report.totalPaidInMonth(), report.totalBalance(),
                null, null, null);
        return t;
    }

    @SuppressWarnings("unchecked")
    private Table arrears(Filters f) {
        Map<String, Object> a = dashboard.arrears();
        Table t = new Table("Arrears (unpaid rent)", List.of("Invoice", "Renter", "Phone", "Unit", "Due date",
                "Days overdue", "Balance", "Status"));
        for (Map<String, Object> m : (List<Map<String, Object>>) a.get("items")) {
            t.add(m.get("invoiceNumber"), m.get("renterName"), m.get("renterPhone"), m.get("unit"), m.get("dueDate"),
                    m.get("daysOverdue"), m.get("balance"), status(String.valueOf(m.get("status"))));
        }
        return t;
    }

    private Table expenses(Filters f) {
        Table t = new Table("Expenses - " + scope(f) + range(f), List.of("Date", "Building", "Category", "Vendor", "Description", "Amount"));
        var page = expenses.search(f.buildingId(), null, f.from(), f.to(), null,
                PageRequest.of(0, 100_000, Sort.by("expenseDate")));
        for (Expense e : page.getContent()) {
            t.add(e.getExpenseDate(), e.getBuilding() == null ? "General" : e.getBuilding().getName(), e.getCategory(),
                    e.getVendor(), e.getDescription(), e.getAmount());
        }
        return t;
    }

    private Table bookings(Filters f) {
        BookingStatus status = parse(BookingStatus.class, f.status());
        Table t = new Table("Event bookings - " + scope(f) + range(f), List.of("Date", "Last day", "From", "To", "Space",
                "Building", "Event", "Type", "Customer", "Phone", "Guests", "List price", "Agreed price", "Paid", "Balance", "Status"));
        var page = bookings.search(null, f.buildingId(), status, f.from(), f.to(), null,
                PageRequest.of(0, 100_000, Sort.by("eventDate")));
        for (EventBooking b : page.getContent()) {
            Invoice i = b.getInvoice();
            t.add(b.getEventDate(), b.getEndDate(), b.getStartTime() == null ? null : b.getStartTime().toString(),
                    b.getEndTime() == null ? null : b.getEndTime().toString(), b.getUnit().getUnitNumber(),
                    b.getUnit().getBuilding().getName(), b.getTitle(), b.getEventType(), b.getRenter().getFullName(),
                    b.getRenter().getPhone(), b.getGuests(), b.getListPrice(), b.getPrice(),
                    i == null ? BigDecimal.ZERO : i.getPaidAmount(), i == null ? BigDecimal.ZERO : i.balance(),
                    status(b.getStatus().name()));
        }
        return t;
    }

    @SuppressWarnings("unchecked")
    private Table income(Filters f) {
        YearMonth now = YearMonth.now();
        LocalDate from = f.from() == null ? now.atDay(1) : f.from();
        LocalDate to = f.to() == null ? now.atEndOfMonth() : f.to();
        Map<String, Object> r = dashboard.incomeStatement(from, to);
        Table t = new Table("Income statement " + from + " to " + to, List.of("Building", "Income", "of which events", "Expenses", "Net"));
        for (Map<String, Object> row : (Collection<Map<String, Object>>) r.get("buildings")) {
            t.add(row.get("building"), row.get("income"), row.get("eventIncome"), row.get("expenses"), row.get("net"));
        }
        t.add("Total", r.get("totalIncome"), null, r.get("totalExpenses"), r.get("net"));
        return t;
    }

    private Table rentRoll(Filters f) {
        Table t = new Table("Rent roll - " + scope(f), List.of("Building", "Floor", "Unit", "Renter", "Phone", "Start", "End",
                "Monthly rent", "Paid every (months)", "Renter balance"));
        for (Map<String, Object> m : dashboard.rentRoll()) {
            if (f.buildingId() != null) {
                Lease l = leases.findById((UUID) m.get("leaseId")).orElse(null);
                if (l == null || !l.getUnit().getBuilding().getId().equals(f.buildingId())) continue;
            }
            t.add(m.get("building"), m.get("floor"), m.get("unit"), m.get("renter"), m.get("phone"), m.get("startDate"),
                    m.get("endDate"), m.get("monthlyRent"), m.get("billingCycleMonths"), m.get("balance"));
        }
        return t;
    }

    private static String range(Filters f) {
        if (f.from() == null && f.to() == null) return "";
        return " (" + (f.from() == null ? "..." : f.from()) + " to " + (f.to() == null ? "..." : f.to()) + ")";
    }

    private static String kind(UnitKind k) {
        return switch (k) {
            case UNIT -> "Unit";
            case WHOLE_FLOOR -> "Whole floor";
            case EVENT_SPACE -> "Event space";
        };
    }

    /** OVERDUE becomes "Overdue", NOT_INVOICED becomes "Not invoiced". */
    static String status(String s) {
        if (s == null || s.isEmpty()) return s;
        String x = s.replace('_', ' ').toLowerCase();
        return Character.toUpperCase(x.charAt(0)) + x.substring(1);
    }
}
