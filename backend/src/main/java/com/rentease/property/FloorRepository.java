package com.rentease.property;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FloorRepository extends JpaRepository<Floor, UUID> {
    List<Floor> findByBuildingIdOrderByFloorNumberAsc(UUID buildingId);

    Optional<Floor> findByBuildingIdAndFloorNumber(UUID buildingId, int floorNumber);

    boolean existsByBuildingIdAndFloorNumber(UUID buildingId, int floorNumber);

    boolean existsByBuildingIdAndFloorNumberAndIdNot(UUID buildingId, int floorNumber, UUID id);

    long countByBuildingId(UUID buildingId);
}
