package com.rentease.property;

import com.rentease.common.ApiException;
import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.organization.PlanLimitService;
import com.rentease.property.PropertyDtos.*;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class PropertyService {

    private final BuildingRepository buildings;
    private final UnitRepository units;
    private final PlanLimitService limits;

    public PropertyService(BuildingRepository buildings, UnitRepository units, PlanLimitService limits) {
        this.buildings = buildings;
        this.units = units;
        this.limits = limits;
    }

    // ---------- Buildings ----------
    @Transactional(readOnly = true)
    public PageResponse<BuildingResponse> listBuildings(String q, int page, int size) {
        return PageResponse.of(buildings.search(Pages.like(q), Pages.of(page, size, Sort.by("name"))), this::toResponse);
    }

    @Transactional(readOnly = true)
    public List<BuildingResponse> allBuildings() {
        return buildings.findAllByOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public BuildingResponse getBuilding(UUID id) {
        return toResponse(building(id));
    }

    @Transactional
    public BuildingResponse createBuilding(BuildingRequest r) {
        limits.checkCanAddBuilding();
        if (buildings.existsByNameIgnoreCase(r.name().trim())) {
            throw ApiException.conflict("DUPLICATE_BUILDING", "A building with this name already exists");
        }
        Building b = new Building();
        apply(b, r);
        return toResponse(buildings.save(b));
    }

    @Transactional
    public BuildingResponse updateBuilding(UUID id, BuildingRequest r) {
        Building b = building(id);
        if (buildings.existsByNameIgnoreCaseAndIdNot(r.name().trim(), id)) {
            throw ApiException.conflict("DUPLICATE_BUILDING", "A building with this name already exists");
        }
        apply(b, r);
        return toResponse(b);
    }

    @Transactional
    public void deleteBuilding(UUID id) {
        Building b = building(id);
        if (units.countByBuildingId(id) > 0) {
            throw ApiException.conflict("BUILDING_HAS_UNITS", "Delete or move this building's units first, or mark it inactive");
        }
        buildings.delete(b);
    }

    private void apply(Building b, BuildingRequest r) {
        b.setName(r.name().trim());
        b.setCode(r.code());
        b.setAddress(r.address());
        b.setCity(r.city());
        b.setFloors(r.floors());
        b.setDescription(r.description());
        if (r.active() != null) b.setActive(r.active());
    }

    public Building building(UUID id) {
        return buildings.findById(id).orElseThrow(() -> ApiException.notFound("Building"));
    }

    private BuildingResponse toResponse(Building b) {
        return BuildingResponse.from(b, units.countByBuildingId(b.getId()), units.countByBuildingIdAndStatus(b.getId(), UnitStatus.OCCUPIED));
    }

    // ---------- Units ----------
    @Transactional(readOnly = true)
    public PageResponse<UnitResponse> listUnits(UUID buildingId, UnitStatus status, String q, int page, int size) {
        var sort = Sort.by("building.name").and(Sort.by("floor")).and(Sort.by("unitNumber"));
        return PageResponse.of(units.search(buildingId, status, Pages.like(q), Pages.of(page, size, sort)), UnitResponse::from);
    }

    @Transactional(readOnly = true)
    public UnitResponse getUnit(UUID id) {
        return UnitResponse.from(unit(id));
    }

    @Transactional
    public UnitResponse createUnit(UnitRequest r) {
        limits.checkCanAddUnit();
        Building b = building(r.buildingId());
        if (units.existsByBuildingIdAndUnitNumberIgnoreCase(b.getId(), r.unitNumber().trim())) {
            throw ApiException.conflict("DUPLICATE_UNIT", "Unit " + r.unitNumber() + " already exists in " + b.getName());
        }
        Unit u = new Unit();
        u.setBuilding(b);
        apply(u, r);
        if (r.status() == UnitStatus.OCCUPIED) {
            throw ApiException.badRequest("INVALID_STATUS", "A unit becomes occupied when a lease is activated");
        }
        u.setStatus(r.status() == null ? UnitStatus.VACANT : r.status());
        return UnitResponse.from(units.save(u));
    }

    @Transactional
    public UnitResponse updateUnit(UUID id, UnitRequest r) {
        Unit u = unit(id);
        Building b = building(r.buildingId());
        if (units.existsByBuildingIdAndUnitNumberIgnoreCaseAndIdNot(b.getId(), r.unitNumber().trim(), id)) {
            throw ApiException.conflict("DUPLICATE_UNIT", "Unit " + r.unitNumber() + " already exists in " + b.getName());
        }
        u.setBuilding(b);
        apply(u, r);
        if (r.status() != null && r.status() != u.getStatus()) {
            if (u.getStatus() == UnitStatus.OCCUPIED || r.status() == UnitStatus.OCCUPIED) {
                throw ApiException.badRequest("INVALID_STATUS", "Occupancy changes through leases (activate or terminate)");
            }
            u.setStatus(r.status());
        }
        return UnitResponse.from(u);
    }

    @Transactional
    public void deleteUnit(UUID id) {
        Unit u = unit(id);
        if (u.getStatus() == UnitStatus.OCCUPIED) {
            throw ApiException.conflict("UNIT_OCCUPIED", "An occupied unit cannot be deleted");
        }
        units.delete(u);
    }

    private void apply(Unit u, UnitRequest r) {
        u.setUnitNumber(r.unitNumber().trim());
        u.setFloor(r.floor());
        u.setUnitType(r.unitType());
        u.setAreaSqm(r.areaSqm());
        u.setBedrooms(r.bedrooms());
        u.setMonthlyRent(r.monthlyRent());
        u.setDeposit(r.deposit() == null ? BigDecimal.ZERO : r.deposit());
        u.setDescription(r.description());
    }

    public Unit unit(UUID id) {
        return units.findById(id).orElseThrow(() -> ApiException.notFound("Unit"));
    }
}
