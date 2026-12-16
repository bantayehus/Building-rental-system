package com.rentease.maintenance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MaintenanceRepository extends JpaRepository<MaintenanceRequest, UUID> {

    @EntityGraph(attributePaths = {"unit", "unit.building", "renter", "assignedTo"})
    @Query("select m from MaintenanceRequest m where (:status is null or m.status = :status) " +
           "and (:priority is null or m.priority = :priority) and (:buildingId is null or m.unit.building.id = :buildingId) " +
           "and (:assignedTo is null or m.assignedTo.id = :assignedTo) " +
           "and (:q is null or lower(m.title) like :q or lower(m.unit.unitNumber) like :q)")
    Page<MaintenanceRequest> search(@Param("status") MaintenanceStatus status, @Param("priority") MaintenancePriority priority,
                                    @Param("buildingId") UUID buildingId, @Param("assignedTo") UUID assignedTo,
                                    @Param("q") String q, Pageable pageable);

    @EntityGraph(attributePaths = {"unit", "unit.building", "renter", "assignedTo"})
    List<MaintenanceRequest> findByRenterIdOrderByCreatedAtDesc(UUID renterId);

    long countByStatusIn(Collection<MaintenanceStatus> statuses);
}
