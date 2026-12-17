package com.rentease.dashboard;

import com.rentease.billing.Invoice;
import com.rentease.billing.InvoiceRepository;
import com.rentease.billing.InvoiceStatus;
import com.rentease.billing.RentPaymentRepository;
import com.rentease.expense.ExpenseRepository;
import com.rentease.lease.LeaseDtos.LeaseResponse;
import com.rentease.lease.LeaseRepository;
import com.rentease.lease.LeaseStatus;
import com.rentease.maintenance.MaintenanceRepository;
import com.rentease.maintenance.MaintenanceStatus;
import com.rentease.property.BuildingRepository;
import com.rentease.property.UnitRepository;
import com.rentease.property.UnitStatus;
import com.rentease.renter.RenterRepository;
import com.rentease.setting.OrgSettingsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class DashboardService {

    private final BuildingRepository buildings;
    private final UnitRepository units;
    private final RenterRepository renters;
    private final LeaseRepository leases;
    private final InvoiceRepository invoices;
    private final RentPaymentRepository payments;
    private final ExpenseRepository expenses;
    private final MaintenanceRepository maintenance;
    private final OrgSettingsService settings;
    private final com.rentease.booking.EventBookingRepository bookings;

    public DashboardService(BuildingRepository buildings, UnitRepository units, RenterRepository renters,
                            LeaseRepository leases, InvoiceRepository invoices, RentPaymentRepository payments,
                            ExpenseRepository expenses, MaintenanceRepository maintenance, OrgSettingsService settings,
                            com.rentease.booking.EventBookingRepository bookings) {
        this.bookings = bookings;
        this.buildings = buildings;
        this.units = units;
        this.renters = renters;
        this.leases = leases;
        this.invoices = invoices;
        this.payments = payments;
        this.expenses = expenses;
        this.maintenance = maintenance;
        this.settings = settings;
    }

    /** Key figures. With {@code buildingId}, unit counts, occupancy and expiring leases are for that building only. */
    @Transactional
    public Map<String, Object> dashboard(java.util.UUID buildingId) {
        LocalDate today = LocalDate.now();
        YearMonth month = YearMonth.from(today);
        long totalUnits = units.countCountable(buildingId);
        long occupied = units.countCountableByStatus(buildingId, UnitStatus.OCCUPIED);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("currency", settings.current().getCurrency());
        out.put("buildings", buildings.count());
        out.put("units", totalUnits);
        out.put("occupiedUnits", occupied);
        out.put("vacantUnits", totalUnits - occupied);
        out.put("eventSpaces", units.countByKind(com.rentease.property.UnitKind.EVENT_SPACE));
        out.put("upcomingEvents", bookings.countUpcoming(today));
        out.put("occupancyRate", totalUnits == 0 ? 0 : BigDecimal.valueOf(occupied * 100.0 / totalUnits).setScale(1, RoundingMode.HALF_UP));
        out.put("renters", renters.count());
        out.put("activeLeases", leases.countByStatus(LeaseStatus.ACTIVE));
        out.put("invoicedThisMonth", invoices.sumInvoiced(month.atDay(1), month.atEndOfMonth()));
        out.put("collectedThisMonth", payments.sumCollected(month.atDay(1), month.atEndOfMonth()));
        out.put("expensesThisMonth", expenses.sumBetween(month.atDay(1), month.atEndOfMonth()));
        out.put("outstanding", invoices.sumOutstanding());
        out.put("overdueInvoices", invoices.countByStatus(InvoiceStatus.OVERDUE));
        out.put("openMaintenance", maintenance.countByStatusIn(List.of(MaintenanceStatus.OPEN, MaintenanceStatus.IN_PROGRESS)));
        int alertDays = settings.current().getLeaseExpiryAlertDays();
        out.put("expiringLeases", leases.findActiveEndingBetween(today, today.plusDays(alertDays)).stream()
                .filter(l -> buildingId == null || l.getUnit().getBuilding().getId().equals(buildingId))
                .map(LeaseResponse::from).toList());
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = month.minusMonths(i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", ym.toString());
            row.put("invoiced", invoices.sumInvoiced(ym.atDay(1), ym.atEndOfMonth()));
            row.put("collected", payments.sumCollected(ym.atDay(1), ym.atEndOfMonth()));
            row.put("expenses", expenses.sumBetween(ym.atDay(1), ym.atEndOfMonth()));
            trend.add(row);
        }
        out.put("monthlyTrend", trend);
        return out;
    }

    /** Rent collected minus expenses for each building in a date range. */
    @Transactional(readOnly = true)
    public Map<String, Object> incomeStatement(LocalDate from, LocalDate to) {
        Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
        buildings.findAllByOrderByNameAsc().forEach(b -> rows.put(b.getId().toString(), row(b.getName())));
        for (Object[] r : payments.collectedByBuilding(from, to)) {
            rows.computeIfAbsent(String.valueOf(r[0]), k -> row((String) r[1])).put("income", r[2]);
        }
        for (Object[] r : bookings.collectedByBuilding(from, to)) {
            var row = rows.get(String.valueOf(r[0]));
            if (row == null) continue;
            row.put("eventIncome", r[1]);
            row.put("income", ((BigDecimal) row.get("income")).add((BigDecimal) r[1]));
        }
        for (Object[] r : expenses.sumByBuilding(from, to)) {
            String key = r[0] == null ? "general" : r[0].toString();
            rows.computeIfAbsent(key, k -> row(r[1] == null ? "General (no building)" : (String) r[1])).put("expenses", r[2]);
        }
        BigDecimal totalIncome = BigDecimal.ZERO, totalExpenses = BigDecimal.ZERO;
        for (var row : rows.values()) {
            BigDecimal inc = (BigDecimal) row.get("income"), exp = (BigDecimal) row.get("expenses");
            row.put("net", inc.subtract(exp));
            totalIncome = totalIncome.add(inc);
            totalExpenses = totalExpenses.add(exp);
        }
        List<Map<String, Object>> byCategory = new ArrayList<>();
        for (Object[] r : expenses.sumByCategory(from, to)) byCategory.add(Map.of("category", r[0], "amount", r[1]));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", from);
        out.put("to", to);
        out.put("buildings", rows.values());
        out.put("totalIncome", totalIncome);
        out.put("totalExpenses", totalExpenses);
        out.put("net", totalIncome.subtract(totalExpenses));
        out.put("expensesByCategory", byCategory);
        return out;
    }

    private static Map<String, Object> row(String name) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("building", name);
        m.put("income", BigDecimal.ZERO);
        m.put("eventIncome", BigDecimal.ZERO);
        m.put("expenses", BigDecimal.ZERO);
        return m;
    }

    /** Unpaid invoices grouped by how many days they are past due. */
    @Transactional(readOnly = true)
    public Map<String, Object> arrears() {
        LocalDate today = LocalDate.now();
        Map<String, BigDecimal> buckets = new LinkedHashMap<>();
        for (String b : List.of("current", "1-30", "31-60", "61-90", "90+")) buckets.put(b, BigDecimal.ZERO);
        List<Map<String, Object>> items = new ArrayList<>();
        List<Invoice> open = invoices.findByStatusIn(EnumSet.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE));
        open.sort(Comparator.comparing(Invoice::getDueDate));
        for (Invoice i : open) {
            long days = Math.max(0, ChronoUnit.DAYS.between(i.getDueDate(), today));
            String bucket = days == 0 ? "current" : days <= 30 ? "1-30" : days <= 60 ? "31-60" : days <= 90 ? "61-90" : "90+";
            buckets.merge(bucket, i.balance(), BigDecimal::add);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("invoiceId", i.getId());
            m.put("invoiceNumber", i.getInvoiceNumber());
            m.put("renterName", i.getRenter().getFullName());
            m.put("renterPhone", i.getRenter().getPhone());
            m.put("unit", i.getLease() == null ? null : i.getLease().getUnit().getBuilding().getName() + " / " + i.getLease().getUnit().getUnitNumber());
            m.put("dueDate", i.getDueDate());
            m.put("daysOverdue", days);
            m.put("balance", i.balance());
            m.put("status", i.getStatus());
            items.add(m);
        }
        return Map.of("buckets", buckets, "total", buckets.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add), "items", items);
    }

    /** Every active lease with its rent and the renter's balance. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> rentRoll() {
        List<Map<String, Object>> out = new ArrayList<>();
        leases.findByStatus(LeaseStatus.ACTIVE).stream()
                .sorted(Comparator.comparing((com.rentease.lease.Lease l) -> l.getUnit().getBuilding().getName())
                        .thenComparing(l -> l.getUnit().getUnitNumber()))
                .forEach(l -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("leaseId", l.getId());
                    m.put("building", l.getUnit().getBuilding().getName());
                    m.put("unit", l.getUnit().getUnitNumber());
                    m.put("floor", l.getUnit().getFloor().getName());
                    m.put("renter", l.getRenter().getFullName());
                    m.put("phone", l.getRenter().getPhone());
                    m.put("startDate", l.getStartDate());
                    m.put("endDate", l.getEndDate());
                    m.put("monthlyRent", l.getMonthlyRent());
                    m.put("billingCycleMonths", l.getBillingCycleMonths());
                    m.put("balance", invoices.sumOutstandingForRenter(l.getRenter().getId()));
                    out.add(m);
                });
        return out;
    }
}
