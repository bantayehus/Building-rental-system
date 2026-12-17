package com.rentease.booking;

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

public interface EventBookingRepository extends JpaRepository<EventBooking, UUID> {

    @EntityGraph(attributePaths = {"unit", "unit.building", "unit.floor", "renter", "invoice"})
    @Query("select b from EventBooking b where (:unitId is null or b.unit.id = :unitId) " +
           "and (:buildingId is null or b.unit.building.id = :buildingId) " +
           "and (:status is null or b.status = :status) " +
           "and (cast(:from as date) is null or b.endDate >= :from) and (cast(:to as date) is null or b.eventDate <= :to) " +
           "and (:q is null or lower(b.title) like :q or lower(b.renter.fullName) like :q or lower(b.renter.phone) like :q)")
    Page<EventBooking> search(@Param("unitId") UUID unitId, @Param("buildingId") UUID buildingId,
                              @Param("status") BookingStatus status, @Param("from") LocalDate from,
                              @Param("to") LocalDate to, @Param("q") String q, Pageable pageable);

    /** Confirmed bookings of the space whose days overlap the range (time of day is checked in code). */
    @EntityGraph(attributePaths = {"renter"})
    @Query("select b from EventBooking b where b.unit.id = :unitId and b.status <> com.rentease.booking.BookingStatus.CANCELLED " +
           "and b.id <> :excludeId and b.eventDate <= :end and b.endDate >= :start")
    List<EventBooking> findOverlapping(@Param("unitId") UUID unitId, @Param("start") LocalDate start,
                                       @Param("end") LocalDate end, @Param("excludeId") UUID excludeId);

    @Query("select count(b) from EventBooking b where b.status = com.rentease.booking.BookingStatus.CONFIRMED and b.eventDate >= :from")
    long countUpcoming(@Param("from") LocalDate from);

    @Query("select b.unit.building.id, coalesce(sum(p.amount), 0) from RentPayment p, EventBooking b " +
           "where b.invoice = p.invoice and p.paidOn between :from and :to group by b.unit.building.id")
    List<Object[]> collectedByBuilding(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select coalesce(sum(b.price), 0) from EventBooking b where b.status <> com.rentease.booking.BookingStatus.CANCELLED and b.eventDate between :from and :to")
    BigDecimal sumBooked(@Param("from") LocalDate from, @Param("to") LocalDate to);

    long countByUnitId(UUID unitId);

    long countByRenterId(UUID renterId);
}
