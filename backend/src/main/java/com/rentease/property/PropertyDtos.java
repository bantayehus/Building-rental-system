package com.rentease.property;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class PropertyDtos {
    private PropertyDtos() {}

    public record BuildingRequest(@NotBlank @Size(max = 200) String name, @Size(max = 50) String code,
                                  @Size(max = 500) String address, @Size(max = 100) String city,
                                  @Min(0) @Max(300) Integer floors, @Size(max = 1000) String description, Boolean active) {}

    public record BuildingResponse(UUID id, String name, String code, String address, String city, Integer floors,
                                   String description, boolean active, long totalUnits, long occupiedUnits,
                                   Instant createdAt) {
        public static BuildingResponse from(Building b, long total, long occupied) {
            return new BuildingResponse(b.getId(), b.getName(), b.getCode(), b.getAddress(), b.getCity(), b.getFloors(),
                    b.getDescription(), b.isActive(), total, occupied, b.getCreatedAt());
        }
    }

    public record UnitRequest(@NotNull UUID buildingId, @NotBlank @Size(max = 50) String unitNumber,
                              @Min(-10) @Max(300) Integer floor, @Size(max = 80) String unitType,
                              @DecimalMin("0") BigDecimal areaSqm, @Min(0) @Max(50) Integer bedrooms,
                              @NotNull @DecimalMin("0") BigDecimal monthlyRent, @DecimalMin("0") BigDecimal deposit,
                              UnitStatus status, @Size(max = 1000) String description) {}

    public record UnitResponse(UUID id, UUID buildingId, String buildingName, String unitNumber, Integer floor,
                               String unitType, BigDecimal areaSqm, Integer bedrooms, BigDecimal monthlyRent,
                               BigDecimal deposit, UnitStatus status, String description) {
        public static UnitResponse from(Unit u) {
            return new UnitResponse(u.getId(), u.getBuilding().getId(), u.getBuilding().getName(), u.getUnitNumber(),
                    u.getFloor(), u.getUnitType(), u.getAreaSqm(), u.getBedrooms(), u.getMonthlyRent(), u.getDeposit(),
                    u.getStatus(), u.getDescription());
        }
    }
}
