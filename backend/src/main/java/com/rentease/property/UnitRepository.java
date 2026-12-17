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

    /**
     * Units counted for occupancy: ordinary units, plus whole-floor spaces on floors that have no
     * separate units (otherwise the floor would be counted twice). Event spaces are never counted.
     */
    String COUNTABLE = "(u.kind = com.rentease.property.UnitKind.UNIT or (u.kind = com.rentease.property.UnitKind.WHOLE_FLOOR " +
            "and not exists (select 1 from Unit x where x.floor = u.floor and x.kind = com.rentease.property.UnitKind.UNIT)))";

    @EntityGraph(attributePaths = {"building", "floor"})
    @Query("select u from Unit u where (:buildingId is null or u.building.id = :buildingId) " +
           "and (:floorId is null or u.floor.id = :floorId) " +
           "and (:status is null or u.status = :status) " +
           "and (:kind is null or u.kind = :kind) " +
           "and (:q is null or lower(u.unitNumber) like :q or lower(u.unitType) like :q)")
    Page<Unit> search(@Param("buildingId") UUID buildingId, @Param("floorId") UUID floorId,
                      @Param("status") UnitStatus status, @Param("kind") UnitKind kind,
                      @Param("q") String q, Pageable pageable);

    @EntityGraph(attributePaths = {"building", "floor"})
    @Query("select u from Unit u where (:buildingId is null or u.building.id = :buildingId) " +
           "and (:status is null or u.status = :status) and (:kind is null or u.kind = :kind) " +
           "order by u.building.name, u.floor.floorNumber, u.unitNumber")
    List<Unit> findForExport(@Param("buildingId") UUID buildingId, @Param("status") UnitStatus status,
                             @Param("kind") UnitKind kind);

    @Query("select count(u) from Unit u where " + COUNTABLE + " and (:buildingId is null or u.building.id = :buildingId)")
    long countCountable(@Param("buildingId") UUID buildingId);

    @Query("select count(u) from Unit u where " + COUNTABLE + " and (:buildingId is null or u.building.id = :buildingId) and u.status = :status")
    long countCountableByStatus(@Param("buildingId") UUID buildingId, @Param("status") UnitStatus status);

    long countByKind(UnitKind kind);

    long countByBuildingId(UUID buildingId);

    long countByFloorId(UUID floorId);

    boolean existsByBuildingIdAndUnitNumberIgnoreCase(UUID buildingId, String unitNumber);

    boolean existsByBuildingIdAndUnitNumberIgnoreCaseAndIdNot(UUID buildingId, String unitNumber, UUID id);

    @EntityGraph(attributePaths = {"building", "floor"})
    List<Unit> findByFloorIdOrderByUnitNumberAsc(UUID floorId);

    @Query("select count(u) from Unit u where u.floor.id = :floorId and u.kind = com.rentease.property.UnitKind.UNIT and u.status = com.rentease.property.UnitStatus.OCCUPIED")
    long countOccupiedUnitsOnFloor(@Param("floorId") UUID floorId);
}
