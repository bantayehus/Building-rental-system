package com.rentease.dashboard;

import com.rentease.billing.Invoice;
import com.rentease.billing.InvoiceRepository;
import com.rentease.billing.InvoiceStatus;
import com.rentease.billing.RentPayment;
import com.rentease.billing.RentPaymentRepository;
import com.rentease.common.Money;
import com.rentease.lease.Lease;
import com.rentease.lease.LeaseRepository;
import com.rentease.property.UnitKind;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Who has paid for a month and who has not. For each lease running in the month it shows the rent due for that
 * month, the invoices that cover it and their state, and the money actually received during the month.
 */
@Service
public class CollectionReportService {

    public enum CollectionStatus { PAID, PARTIAL, UNPAID, OVERDUE, NOT_INVOICED }

    public record Row(UUID leaseId, UUID renterId, String renter, String phone, String building, String unit,
                      String floor, BigDecimal monthlyRent, BigDecimal dueForMonth, BigDecimal paidInMonth,
                      BigDecimal balance, LocalDate paidUntil, List<String> invoices, CollectionStatus status) {}

    public record Report(String month, UUID buildingId, List<Row> rows, Map<CollectionStatus, Long> counts,
                         BigDecimal totalDue, BigDecimal totalPaidInMonth, BigDecimal totalBalance) {}

    private final LeaseRepository leases;
    private final InvoiceRepository invoices;
    private final RentPaymentRepository payments;

    public CollectionReportService(LeaseRepository leases, InvoiceRepository invoices, RentPaymentRepository payments) {
        this.leases = leases;
        this.invoices = invoices;
        this.payments = payments;
    }

    @Transactional(readOnly = true)
    public Report report(YearMonth month, UUID buildingId, CollectionStatus only) {
        LocalDate from = month.atDay(1), to = month.atEndOfMonth();
        List<Lease> list = leases.findActiveDuring(from, to, buildingId);
        Set<UUID> ids = list.stream().map(Lease::getId).collect(Collectors.toSet());
        Map<UUID, List<Invoice>> byLease = ids.isEmpty() ? Map.of()
                : invoices.findLiveByLeaseIds(ids).stream().collect(Collectors.groupingBy(i -> i.getLease().getId()));
        Map<UUID, BigDecimal> paidIn = new HashMap<>();
        if (!ids.isEmpty()) {
            for (RentPayment p : payments.findByLeaseIdsPaidBetween(ids, from, to)) {
                paidIn.merge(p.getInvoice().getLease().getId(), p.getAmount(), BigDecimal::add);
            }
        }
        List<Row> rows = new ArrayList<>();
        Map<CollectionStatus, Long> counts = new EnumMap<>(CollectionStatus.class);
        for (CollectionStatus s : CollectionStatus.values()) counts.put(s, 0L);
        BigDecimal totalDue = BigDecimal.ZERO, totalPaid = BigDecimal.ZERO, totalBalance = BigDecimal.ZERO;
        for (Lease l : list) {
            LocalDate leaseEnd = l.getTerminatedAt() != null ? l.getTerminatedAt() : l.getEndDate();
            LocalDate a = l.getStartDate().isAfter(from) ? l.getStartDate() : from;
            LocalDate b = leaseEnd.isBefore(to) ? leaseEnd : to;
            long days = ChronoUnit.DAYS.between(a, b) + 1;
            BigDecimal due = days >= month.lengthOfMonth() ? l.getMonthlyRent()
                    : Money.of(l.getMonthlyRent().multiply(BigDecimal.valueOf(days)).divide(BigDecimal.valueOf(month.lengthOfMonth()), 2, java.math.RoundingMode.HALF_UP));
            List<Invoice> all = byLease.getOrDefault(l.getId(), List.of());
            List<Invoice> covering = all.stream()
                    .filter(i -> i.getPeriodStart() != null && !i.getPeriodStart().isAfter(to) && !i.getPeriodEnd().isBefore(from))
                    .sorted(Comparator.comparing(Invoice::getPeriodStart)).toList();
            BigDecimal balance = covering.stream().map(Invoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
            LocalDate paidUntil = all.stream().filter(i -> i.getPeriodEnd() != null && i.getStatus() == InvoiceStatus.PAID)
                    .map(Invoice::getPeriodEnd).max(Comparator.naturalOrder()).orElse(null);
            CollectionStatus status;
            if (covering.isEmpty()) status = CollectionStatus.NOT_INVOICED;
            else if (covering.stream().allMatch(i -> i.getStatus() == InvoiceStatus.PAID)) status = CollectionStatus.PAID;
            else if (covering.stream().anyMatch(i -> i.getStatus() == InvoiceStatus.OVERDUE)) status = CollectionStatus.OVERDUE;
            else if (covering.stream().anyMatch(i -> i.getPaidAmount().signum() > 0)) status = CollectionStatus.PARTIAL;
            else status = CollectionStatus.UNPAID;
            if (only != null && only != status) continue;
            counts.merge(status, 1L, Long::sum);
            BigDecimal paid = paidIn.getOrDefault(l.getId(), BigDecimal.ZERO);
            String unit = l.getUnit().getKind() == UnitKind.WHOLE_FLOOR ? "Whole floor" : l.getUnit().getUnitNumber();
            rows.add(new Row(l.getId(), l.getRenter().getId(), l.getRenter().getFullName(), l.getRenter().getPhone(),
                    l.getUnit().getBuilding().getName(), unit, l.getUnit().getFloor().getName(), l.getMonthlyRent(), due,
                    Money.of(paid), Money.of(balance), paidUntil, covering.stream().map(Invoice::getInvoiceNumber).toList(), status));
            totalDue = totalDue.add(due);
            totalPaid = totalPaid.add(paid);
            totalBalance = totalBalance.add(balance);
        }
        return new Report(month.toString(), buildingId, rows, counts, Money.of(totalDue), Money.of(totalPaid), Money.of(totalBalance));
    }
}
