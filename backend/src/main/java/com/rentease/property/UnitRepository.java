package com.rentease.property;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface UnitRepository extends JpaRepository<Unit, UUID> {

    @EntityGraph(attributePaths = "building")
    @Query("select u from Unit u where (:buildingId is null or u.building.id = :buildingId) " +
           "and (:status is null or u.status = :status) " +
           "and (:q is null or lower(u.unitNumber) like :q or lower(u.unitType) like :q)")
    Page<Unit> search(@Param("buildingId") UUID buildingId, @Param("status") UnitStatus status,
                      @Param("q") String q, Pageable pageable);

    long countByStatus(UnitStatus status);

    long countByBuildingId(UUID buildingId);

    long countByBuildingIdAndStatus(UUID buildingId, UnitStatus status);

    boolean existsByBuildingIdAndUnitNumberIgnoreCase(UUID buildingId, String unitNumber);

    boolean existsByBuildingIdAndUnitNumberIgnoreCaseAndIdNot(UUID buildingId, String unitNumber, UUID id);

    @EntityGraph(attributePaths = "building")
    List<Unit> findByBuildingIdOrderByFloorAscUnitNumberAsc(UUID buildingId);
}
