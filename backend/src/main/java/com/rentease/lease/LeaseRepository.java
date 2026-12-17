package com.rentease.lease;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface LeaseRepository extends JpaRepository<Lease, UUID> {

    @EntityGraph(attributePaths = {"unit", "unit.building", "renter"})
    @Query("select l from Lease l where (:status is null or l.status = :status) " +
           "and (:renterId is null or l.renter.id = :renterId) " +
           "and (:buildingId is null or l.unit.building.id = :buildingId) " +
           "and (:q is null or lower(l.renter.fullName) like :q or lower(l.unit.unitNumber) like :q)")
    Page<Lease> search(@Param("status") LeaseStatus status, @Param("renterId") UUID renterId,
                       @Param("buildingId") UUID buildingId, @Param("q") String q, Pageable pageable);

    @EntityGraph(attributePaths = {"unit", "unit.building", "unit.floor", "renter"})
    List<Lease> findByStatus(LeaseStatus status);

    @EntityGraph(attributePaths = {"unit", "unit.building", "renter"})
    List<Lease> findByRenterIdOrderByStartDateDesc(UUID renterId);

    long countByRenterId(UUID renterId);

    long countByUnitId(UUID unitId);

    /** Leases that were active at some point of the range, for monthly reports. */
    @EntityGraph(attributePaths = {"unit", "unit.building", "unit.floor", "renter"})
    @Query("select l from Lease l where l.status <> com.rentease.lease.LeaseStatus.DRAFT and l.startDate <= :to " +
           "and coalesce(l.terminatedAt, l.endDate) >= :from and (:buildingId is null or l.unit.building.id = :buildingId) " +
           "order by l.unit.building.name, l.unit.unitNumber")
    List<Lease> findActiveDuring(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("buildingId") UUID buildingId);

    @EntityGraph(attributePaths = {"unit", "unit.building", "unit.floor", "renter"})
    @Query("select l from Lease l where (:status is null or l.status = :status) and (:buildingId is null or l.unit.building.id = :buildingId) " +
           "order by l.unit.building.name, l.unit.unitNumber, l.startDate")
    List<Lease> findForExport(@Param("status") LeaseStatus status, @Param("buildingId") UUID buildingId);

    long countByRenterIdAndStatus(UUID renterId, LeaseStatus status);

    long countByStatus(LeaseStatus status);

    /** Active or draft leases on the unit whose dates overlap the given range. */
    @Query("select count(l) from Lease l where l.unit.id = :unitId and l.status = com.rentease.lease.LeaseStatus.ACTIVE " +
           "and l.id <> :excludeId and l.startDate <= :end and l.endDate >= :start")
    long countOverlappingActive(@Param("unitId") UUID unitId, @Param("start") LocalDate start,
                                @Param("end") LocalDate end, @Param("excludeId") UUID excludeId);

    @EntityGraph(attributePaths = {"unit", "unit.building", "renter"})
    @Query("select l from Lease l where l.status = com.rentease.lease.LeaseStatus.ACTIVE and l.endDate between :from and :to order by l.endDate")
    List<Lease> findActiveEndingBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select l from Lease l where l.status = com.rentease.lease.LeaseStatus.ACTIVE and l.endDate < :today")
    List<Lease> findActiveEndedBefore(@Param("today") LocalDate today);
}
