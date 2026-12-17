package com.rentease.property;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PropertyDtos {
    private PropertyDtos() {}

    /** {@code floors} = number of floors above ground; floors 0..floors-1 are created automatically on create. */
    public record BuildingRequest(@NotBlank @Size(max = 200) String name, @Size(max = 50) String code,
                                  @Size(max = 500) String address, @Size(max = 100) String city,
                                  @Min(0) @Max(300) Integer floors, @Size(max = 1000) String description, Boolean active) {}

    public record BuildingResponse(UUID id, String name, String code, String address, String city, Integer floors,
                                   String description, boolean active, long totalUnits, long occupiedUnits,
                                   long floorCount, Instant createdAt) {
        public static BuildingResponse from(Building b, long total, long occupied, long floorCount) {
            return new BuildingResponse(b.getId(), b.getName(), b.getCode(), b.getAddress(), b.getCity(), b.getFloors(),
                    b.getDescription(), b.isActive(), total, occupied, floorCount, b.getCreatedAt());
        }
    }

    public record FloorRequest(@NotNull UUID buildingId, @NotNull @Min(-10) @Max(300) Integer floorNumber,
                               @Size(max = 100) String name, @Size(max = 1000) String description) {}

    public record FloorResponse(UUID id, UUID buildingId, String buildingName, int floorNumber, String name,
                                String description, long units, long occupied) {
        public static FloorResponse from(Floor f, long units, long occupied) {
            return new FloorResponse(f.getId(), f.getBuilding().getId(), f.getBuilding().getName(), f.getFloorNumber(),
                    f.getName(), f.getDescription(), units, occupied);
        }
    }

    /** Creates many units on a floor at once, e.g. 101..110 with the same price. */
    public record BulkUnitsRequest(@NotNull UUID floorId, @NotBlank @Size(max = 20) String prefix,
                                   @NotNull @Min(1) @Max(500) Integer from, @NotNull @Min(1) @Max(500) Integer to,
                                   @Size(max = 80) String unitType, @DecimalMin("0") BigDecimal areaSqm,
                                   @NotNull @DecimalMin("0") BigDecimal monthlyRent, @DecimalMin("0") BigDecimal deposit) {}

    public record UnitRequest(@NotNull UUID floorId, @NotBlank @Size(max = 50) String unitNumber, UnitKind kind,
                              @Size(max = 80) String unitType,
                              @DecimalMin("0") BigDecimal areaSqm, @Min(0) @Max(50) Integer bedrooms,
                              @DecimalMin("0") BigDecimal monthlyRent, @DecimalMin("0") BigDecimal deposit,
                              @DecimalMin("0") BigDecimal eventPrice, EventPriceUnit eventPriceUnit,
                              @Min(0) @Max(100000) Integer capacity,
                              UnitStatus status, @Size(max = 1000) String description) {}

    public record UnitResponse(UUID id, UUID buildingId, String buildingName, UUID floorId, Integer floor, String floorName,
                               String unitNumber, UnitKind kind, String unitType, BigDecimal areaSqm, Integer bedrooms,
                               BigDecimal monthlyRent, BigDecimal deposit, BigDecimal eventPrice,
                               EventPriceUnit eventPriceUnit, Integer capacity, UnitStatus status, String description) {
        public static UnitResponse from(Unit u) {
            var f = u.getFloor();
            return new UnitResponse(u.getId(), u.getBuilding().getId(), u.getBuilding().getName(), f.getId(),
                    f.getFloorNumber(), f.getName(), u.getUnitNumber(), u.getKind(), u.getUnitType(), u.getAreaSqm(),
                    u.getBedrooms(), u.getMonthlyRent(), u.getDeposit(), u.getEventPrice(), u.getEventPriceUnit(),
                    u.getCapacity(), u.getStatus(), u.getDescription());
        }
    }

    /** One floor with its spaces, for the building layout screen. */
    public record FloorLayout(FloorResponse floor, List<UnitResponse> units) {}
}
