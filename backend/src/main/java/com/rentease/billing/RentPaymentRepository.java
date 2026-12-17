package com.rentease.billing;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface RentPaymentRepository extends JpaRepository<RentPayment, UUID> {

    @EntityGraph(attributePaths = {"invoice", "renter"})
    @Query("select p from RentPayment p where (:renterId is null or p.renter.id = :renterId) " +
           "and (cast(:from as date) is null or p.paidOn >= :from) and (cast(:to as date) is null or p.paidOn <= :to) " +
           "and (:q is null or lower(p.receiptNumber) like :q or lower(p.renter.fullName) like :q or lower(coalesce(p.reference, '')) like :q)")
    Page<RentPayment> search(@Param("renterId") UUID renterId, @Param("from") LocalDate from, @Param("to") LocalDate to,
                             @Param("q") String q, Pageable pageable);

    @EntityGraph(attributePaths = {"invoice", "renter"})
    List<RentPayment> findByInvoiceIdOrderByPaidOnAsc(UUID invoiceId);

    @EntityGraph(attributePaths = {"invoice", "renter"})
    List<RentPayment> findByRenterIdOrderByPaidOnDesc(UUID renterId);

    @Query("select p from RentPayment p where p.invoice.lease.id in :leaseIds and p.paidOn between :from and :to")
    List<RentPayment> findByLeaseIdsPaidBetween(@Param("leaseIds") java.util.Collection<UUID> leaseIds,
                                                @Param("from") LocalDate from, @Param("to") LocalDate to);

    @EntityGraph(attributePaths = {"invoice", "renter"})
    @Query("select p from RentPayment p where (cast(:from as date) is null or p.paidOn >= :from) " +
           "and (cast(:to as date) is null or p.paidOn <= :to) order by p.paidOn, p.receiptNumber")
    List<RentPayment> findForExport(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select coalesce(sum(p.amount), 0) from RentPayment p where p.paidOn between :from and :to")
    BigDecimal sumCollected(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Rent collected per building in a date range: [buildingId, buildingName, amount]. */
    @Query("select b.id, b.name, coalesce(sum(p.amount), 0) from RentPayment p join p.invoice i join i.lease l " +
           "join l.unit u join u.building b where p.paidOn between :from and :to group by b.id, b.name")
    List<Object[]> collectedByBuilding(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
