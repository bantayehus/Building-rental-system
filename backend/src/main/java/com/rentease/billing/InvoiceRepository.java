package com.rentease.billing;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    @EntityGraph(attributePaths = {"renter", "lease", "lease.unit", "lease.unit.building"})
    @Query("select i from Invoice i left join i.lease l left join l.unit u where (:status is null or i.status = :status) " +
           "and (:renterId is null or i.renter.id = :renterId) and (:leaseId is null or l.id = :leaseId) " +
           "and (:buildingId is null or u.building.id = :buildingId) " +
           "and (cast(:from as date) is null or i.issueDate >= :from) and (cast(:to as date) is null or i.issueDate <= :to) " +
           "and (:q is null or lower(i.invoiceNumber) like :q or lower(i.renter.fullName) like :q)")
    Page<Invoice> search(@Param("status") InvoiceStatus status, @Param("renterId") UUID renterId,
                         @Param("leaseId") UUID leaseId, @Param("buildingId") UUID buildingId,
                         @Param("from") LocalDate from, @Param("to") LocalDate to, @Param("q") String q, Pageable pageable);

    List<Invoice> findByStatusInAndDueDateBefore(Collection<InvoiceStatus> statuses, LocalDate date);

    List<Invoice> findByLeaseIdAndStatusIn(UUID leaseId, Collection<InvoiceStatus> statuses);

    @Query("select i from Invoice i where i.lease.id in :leaseIds and i.status <> com.rentease.billing.InvoiceStatus.VOID")
    List<Invoice> findLiveByLeaseIds(@Param("leaseIds") Collection<UUID> leaseIds);

    @EntityGraph(attributePaths = {"renter", "lease", "lease.unit", "lease.unit.building"})
    @Query("select i from Invoice i left join i.lease l left join l.unit u where (:status is null or i.status = :status) " +
           "and (:buildingId is null or u.building.id = :buildingId) " +
           "and (cast(:from as date) is null or i.issueDate >= :from) and (cast(:to as date) is null or i.issueDate <= :to) " +
           "order by i.issueDate, i.invoiceNumber")
    List<Invoice> findForExport(@Param("status") InvoiceStatus status, @Param("buildingId") UUID buildingId,
                                @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Open invoices due on the given date (for reminders). */
    @EntityGraph(attributePaths = {"renter", "lease", "lease.unit", "lease.unit.building"})
    @Query("select i from Invoice i where i.dueDate = :due and i.status in " +
           "(com.rentease.billing.InvoiceStatus.ISSUED, com.rentease.billing.InvoiceStatus.PARTIALLY_PAID, com.rentease.billing.InvoiceStatus.OVERDUE)")
    List<Invoice> findOpenDueOn(@Param("due") LocalDate due);

    /** Open invoices due between two dates, both included (for owner alerts). */
    @EntityGraph(attributePaths = {"renter", "lease", "lease.unit", "lease.unit.building"})
    @Query("select i from Invoice i where i.dueDate between :from and :to and i.total > i.paidAmount and i.status in " +
           "(com.rentease.billing.InvoiceStatus.ISSUED, com.rentease.billing.InvoiceStatus.PARTIALLY_PAID, com.rentease.billing.InvoiceStatus.OVERDUE)")
    List<Invoice> findOpenDueBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @EntityGraph(attributePaths = {"renter", "lease", "lease.unit", "lease.unit.building"})
    List<Invoice> findByRenterIdOrderByIssueDateDesc(UUID renterId);

    @EntityGraph(attributePaths = {"renter", "lease", "lease.unit", "lease.unit.building"})
    List<Invoice> findByStatusIn(Collection<InvoiceStatus> statuses);

    @Query("select coalesce(sum(i.total), 0) from Invoice i where i.status <> com.rentease.billing.InvoiceStatus.VOID and i.issueDate between :from and :to")
    BigDecimal sumInvoiced(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select coalesce(sum(i.total - i.paidAmount), 0) from Invoice i where i.status in " +
           "(com.rentease.billing.InvoiceStatus.ISSUED, com.rentease.billing.InvoiceStatus.PARTIALLY_PAID, com.rentease.billing.InvoiceStatus.OVERDUE)")
    BigDecimal sumOutstanding();

    @Query("select coalesce(sum(i.total - i.paidAmount), 0) from Invoice i where i.renter.id = :renterId and i.status in " +
           "(com.rentease.billing.InvoiceStatus.ISSUED, com.rentease.billing.InvoiceStatus.PARTIALLY_PAID, com.rentease.billing.InvoiceStatus.OVERDUE)")
    BigDecimal sumOutstandingForRenter(@Param("renterId") UUID renterId);

    long countByStatus(InvoiceStatus status);
}
