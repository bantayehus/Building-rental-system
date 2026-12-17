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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class PropertyService {

    private final BuildingRepository buildings;
    private final FloorRepository floors;
    private final UnitRepository units;
    private final PlanLimitService limits;
    private final com.rentease.lease.LeaseRepository leases;
    private final com.rentease.booking.EventBookingRepository bookings;

    public PropertyService(BuildingRepository buildings, FloorRepository floors, UnitRepository units, PlanLimitService limits,
                           com.rentease.lease.LeaseRepository leases, com.rentease.booking.EventBookingRepository bookings) {
        this.leases = leases;
        this.bookings = bookings;
        this.buildings = buildings;
        this.floors = floors;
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
        b = buildings.save(b);
        ensureFloors(b);
        return toResponse(b);
    }

    @Transactional
    public BuildingResponse updateBuilding(UUID id, BuildingRequest r) {
        Building b = building(id);
        if (buildings.existsByNameIgnoreCaseAndIdNot(r.name().trim(), id)) {
            throw ApiException.conflict("DUPLICATE_BUILDING", "A building with this name already exists");
        }
        apply(b, r);
        ensureFloors(b);
        return toResponse(b);
    }

    @Transactional
    public void deleteBuilding(UUID id) {
        Building b = building(id);
        if (units.countByBuildingId(id) > 0) {
            throw ApiException.conflict("BUILDING_HAS_UNITS", "Delete or move this building's units first, or mark it inactive");
        }
        floors.deleteAll(floors.findByBuildingIdOrderByFloorNumberAsc(id));
        buildings.delete(b);
    }

    /** Creates floors 0..floors-1 that do not exist yet (ground floor = 0). Existing floors are never removed. */
    private void ensureFloors(Building b) {
        int count = b.getFloors() == null ? 0 : b.getFloors();
        for (int n = 0; n < count; n++) {
            if (!floors.existsByBuildingIdAndFloorNumber(b.getId(), n)) {
                Floor f = new Floor();
                f.setBuilding(b);
                f.setFloorNumber(n);
                f.setName(Floor.defaultName(n));
                floors.save(f);
            }
        }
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
        return BuildingResponse.from(b, units.countCountable(b.getId()),
                units.countCountableByStatus(b.getId(), UnitStatus.OCCUPIED), floors.countByBuildingId(b.getId()));
    }

    // ---------- Floors ----------
    @Transactional(readOnly = true)
    public List<FloorResponse> listFloors(UUID buildingId) {
        building(buildingId);
        return floors.findByBuildingIdOrderByFloorNumberAsc(buildingId).stream().map(this::toResponse).toList();
    }

    /** All floors of a building with their spaces, in order. */
    @Transactional(readOnly = true)
    public List<FloorLayout> layout(UUID buildingId) {
        building(buildingId);
        List<FloorLayout> out = new ArrayList<>();
        for (Floor f : floors.findByBuildingIdOrderByFloorNumberAsc(buildingId)) {
            out.add(new FloorLayout(toResponse(f),
                    units.findByFloorIdOrderByUnitNumberAsc(f.getId()).stream().map(UnitResponse::from).toList()));
        }
        return out;
    }

    @Transactional
    public FloorResponse createFloor(FloorRequest r) {
        Building b = building(r.buildingId());
        if (floors.existsByBuildingIdAndFloorNumber(b.getId(), r.floorNumber())) {
            throw ApiException.conflict("DUPLICATE_FLOOR", "Floor " + r.floorNumber() + " already exists in " + b.getName());
        }
        Floor f = new Floor();
        f.setBuilding(b);
        apply(f, r);
        f = floors.save(f);
        syncFloorCount(b);
        return toResponse(f);
    }

    @Transactional
    public FloorResponse updateFloor(UUID id, FloorRequest r) {
        Floor f = floor(id);
        if (!f.getBuilding().getId().equals(r.buildingId())) {
            throw ApiException.badRequest("FLOOR_BUILDING_FIXED", "A floor cannot be moved to another building");
        }
        if (floors.existsByBuildingIdAndFloorNumberAndIdNot(r.buildingId(), r.floorNumber(), id)) {
            throw ApiException.conflict("DUPLICATE_FLOOR", "Floor " + r.floorNumber() + " already exists in this building");
        }
        apply(f, r);
        return toResponse(f);
    }

    @Transactional
    public void deleteFloor(UUID id) {
        Floor f = floor(id);
        if (units.countByFloorId(id) > 0) {
            throw ApiException.conflict("FLOOR_HAS_UNITS", "Delete or move the units on this floor first");
        }
        Building b = f.getBuilding();
        floors.delete(f);
        floors.flush();
        syncFloorCount(b);
    }

    private void syncFloorCount(Building b) {
        long aboveGround = floors.findByBuildingIdOrderByFloorNumberAsc(b.getId()).stream()
                .filter(x -> x.getFloorNumber() >= 0).count();
        b.setFloors((int) aboveGround);
    }

    private void apply(Floor f, FloorRequest r) {
        f.setFloorNumber(r.floorNumber());
        f.setName(r.name() == null || r.name().isBlank() ? Floor.defaultName(r.floorNumber()) : r.name().trim());
        f.setDescription(r.description());
    }

    public Floor floor(UUID id) {
        return floors.findById(id).orElseThrow(() -> ApiException.notFound("Floor"));
    }

    private FloorResponse toResponse(Floor f) {
        List<Unit> list = units.findByFloorIdOrderByUnitNumberAsc(f.getId());
        long occupied = list.stream().filter(u -> u.getStatus() == UnitStatus.OCCUPIED && u.getKind() != UnitKind.EVENT_SPACE).count();
        long count = list.stream().filter(u -> u.getKind() != UnitKind.EVENT_SPACE).count();
        return FloorResponse.from(f, count, occupied);
    }

    // ---------- Units ----------
    @Transactional(readOnly = true)
    public PageResponse<UnitResponse> listUnits(UUID buildingId, UUID floorId, UnitStatus status, UnitKind kind,
                                                String q, int page, int size) {
        var sort = Sort.by("building.name").and(Sort.by("floor.floorNumber")).and(Sort.by("unitNumber"));
        return PageResponse.of(units.search(buildingId, floorId, status, kind, Pages.like(q), Pages.of(page, size, sort)),
                UnitResponse::from);
    }

    @Transactional(readOnly = true)
    public UnitResponse getUnit(UUID id) {
        return UnitResponse.from(unit(id));
    }

    @Transactional
    public UnitResponse createUnit(UnitRequest r) {
        limits.checkCanAddUnit();
        Floor f = floor(r.floorId());
        Building b = f.getBuilding();
        if (units.existsByBuildingIdAndUnitNumberIgnoreCase(b.getId(), r.unitNumber().trim())) {
            throw ApiException.conflict("DUPLICATE_UNIT", "Unit " + r.unitNumber() + " already exists in " + b.getName());
        }
        Unit u = new Unit();
        u.setBuilding(b);
        u.setFloor(f);
        u.setKind(r.kind() == null ? UnitKind.UNIT : r.kind());
        apply(u, r);
        validateKind(u, null);
        if (r.status() == UnitStatus.OCCUPIED) {
            throw ApiException.badRequest("INVALID_STATUS", "A unit becomes occupied when a lease is activated");
        }
        u.setStatus(r.status() == null ? UnitStatus.VACANT : r.status());
        return UnitResponse.from(units.save(u));
    }

    @Transactional
    public List<UnitResponse> createUnits(BulkUnitsRequest r) {
        if (r.to() < r.from()) throw ApiException.badRequest("INVALID_RANGE", "'To' must not be less than 'From'");
        if (r.to() - r.from() >= 200) throw ApiException.badRequest("INVALID_RANGE", "At most 200 units at a time");
        Floor f = floor(r.floorId());
        List<UnitResponse> out = new ArrayList<>();
        for (int n = r.from(); n <= r.to(); n++) {
            String number = r.prefix().trim() + String.format("%02d", n);
            if (units.existsByBuildingIdAndUnitNumberIgnoreCase(f.getBuilding().getId(), number)) {
                throw ApiException.conflict("DUPLICATE_UNIT", "Unit " + number + " already exists in " + f.getBuilding().getName());
            }
            out.add(createUnit(new UnitRequest(f.getId(), number, UnitKind.UNIT, r.unitType(), r.areaSqm(), null,
                    r.monthlyRent(), r.deposit(), null, null, null, null, null)));
        }
        return out;
    }

    @Transactional
    public UnitResponse updateUnit(UUID id, UnitRequest r) {
        Unit u = unit(id);
        Floor f = floor(r.floorId());
        Building b = f.getBuilding();
        if (units.existsByBuildingIdAndUnitNumberIgnoreCaseAndIdNot(b.getId(), r.unitNumber().trim(), id)) {
            throw ApiException.conflict("DUPLICATE_UNIT", "Unit " + r.unitNumber() + " already exists in " + b.getName());
        }
        boolean occupied = u.getStatus() == UnitStatus.OCCUPIED;
        UnitKind kind = r.kind() == null ? u.getKind() : r.kind();
        if (occupied && (kind != u.getKind() || !f.getId().equals(u.getFloor().getId()))) {
            throw ApiException.badRequest("UNIT_OCCUPIED", "The type and floor of an occupied unit cannot change; end its lease first");
        }
        u.setBuilding(b);
        u.setFloor(f);
        u.setKind(kind);
        apply(u, r);
        validateKind(u, id);
        if (r.status() != null && r.status() != u.getStatus()) {
            if (occupied || r.status() == UnitStatus.OCCUPIED) {
                throw ApiException.badRequest("INVALID_STATUS", "Occupancy changes through leases (activate or terminate)");
            }
            u.setStatus(r.status());
        }
        return UnitResponse.from(u);
    }

    private void validateKind(Unit u, UUID selfId) {
        switch (u.getKind()) {
            case EVENT_SPACE -> {
                if (u.getEventPrice() == null || u.getEventPriceUnit() == null) {
                    throw ApiException.badRequest("EVENT_PRICE_REQUIRED", "Enter the event price and what it is charged per");
                }
                if (u.getMonthlyRent() == null) u.setMonthlyRent(BigDecimal.ZERO);
            }
            case UNIT, WHOLE_FLOOR -> {
                if (u.getMonthlyRent() == null) {
                    throw ApiException.badRequest("RENT_REQUIRED", "Enter the monthly rent");
                }
                if (u.getKind() == UnitKind.WHOLE_FLOOR) {
                    boolean another = units.findByFloorIdOrderByUnitNumberAsc(u.getFloor().getId()).stream()
                            .anyMatch(x -> x.getKind() == UnitKind.WHOLE_FLOOR && !x.getId().equals(selfId));
                    if (another) {
                        throw ApiException.conflict("WHOLE_FLOOR_EXISTS", "This floor already has a whole-floor space");
                    }
                }
            }
        }
    }

    @Transactional
    public void deleteUnit(UUID id) {
        Unit u = unit(id);
        if (u.getStatus() == UnitStatus.OCCUPIED) {
            throw ApiException.conflict("UNIT_OCCUPIED", "An occupied unit cannot be deleted");
        }
        if (leases.countByUnitId(id) > 0 || bookings.countByUnitId(id) > 0) {
            throw ApiException.conflict("UNIT_HAS_HISTORY", "This unit has leases or bookings in its history. Mark it under maintenance instead of deleting it.");
        }
        units.delete(u);
    }

    private void apply(Unit u, UnitRequest r) {
        u.setUnitNumber(r.unitNumber().trim());
        u.setUnitType(r.unitType());
        u.setAreaSqm(r.areaSqm());
        u.setBedrooms(r.bedrooms());
        u.setMonthlyRent(r.monthlyRent());
        u.setDeposit(r.deposit() == null ? BigDecimal.ZERO : r.deposit());
        u.setEventPrice(r.eventPrice());
        u.setEventPriceUnit(r.eventPriceUnit());
        u.setCapacity(r.capacity());
        u.setDescription(r.description());
    }

    public Unit unit(UUID id) {
        return units.findById(id).orElseThrow(() -> ApiException.notFound("Unit"));
    }
}
