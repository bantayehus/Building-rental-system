package com.rentease.property;

import com.rentease.common.PageResponse;
import com.rentease.property.PropertyDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT','MAINTENANCE')")
public class PropertyController {

    private final PropertyService service;

    public PropertyController(PropertyService service) {
        this.service = service;
    }

    @GetMapping("/buildings")
    public PageResponse<BuildingResponse> buildings(@RequestParam(required = false) String q,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return service.listBuildings(q, page, size);
    }

    @GetMapping("/buildings/all")
    public List<BuildingResponse> allBuildings() {
        return service.allBuildings();
    }

    @GetMapping("/buildings/{id}")
    public BuildingResponse building(@PathVariable UUID id) {
        return service.getBuilding(id);
    }

    @PostMapping("/buildings")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public BuildingResponse createBuilding(@Valid @RequestBody BuildingRequest r) {
        return service.createBuilding(r);
    }

    @PutMapping("/buildings/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public BuildingResponse updateBuilding(@PathVariable UUID id, @Valid @RequestBody BuildingRequest r) {
        return service.updateBuilding(id, r);
    }

    @DeleteMapping("/buildings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('OWNER')")
    public void deleteBuilding(@PathVariable UUID id) {
        service.deleteBuilding(id);
    }

    // ----- Floors -----
    @GetMapping("/buildings/{id}/floors")
    public List<FloorResponse> floors(@PathVariable UUID id) {
        return service.listFloors(id);
    }

    @GetMapping("/buildings/{id}/layout")
    public List<FloorLayout> layout(@PathVariable UUID id) {
        return service.layout(id);
    }

    @PostMapping("/floors")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public FloorResponse createFloor(@Valid @RequestBody FloorRequest r) {
        return service.createFloor(r);
    }

    @PutMapping("/floors/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public FloorResponse updateFloor(@PathVariable UUID id, @Valid @RequestBody FloorRequest r) {
        return service.updateFloor(id, r);
    }

    @DeleteMapping("/floors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public void deleteFloor(@PathVariable UUID id) {
        service.deleteFloor(id);
    }

    // ----- Units and spaces -----
    @GetMapping("/units")
    public PageResponse<UnitResponse> units(@RequestParam(required = false) UUID buildingId,
                                            @RequestParam(required = false) UUID floorId,
                                            @RequestParam(required = false) UnitStatus status,
                                            @RequestParam(required = false) UnitKind kind,
                                            @RequestParam(required = false) String q,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return service.listUnits(buildingId, floorId, status, kind, q, page, size);
    }

    @PostMapping("/units/bulk")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public List<UnitResponse> createUnits(@Valid @RequestBody BulkUnitsRequest r) {
        return service.createUnits(r);
    }

    @GetMapping("/units/{id}")
    public UnitResponse unit(@PathVariable UUID id) {
        return service.getUnit(id);
    }

    @PostMapping("/units")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public UnitResponse createUnit(@Valid @RequestBody UnitRequest r) {
        return service.createUnit(r);
    }

    @PutMapping("/units/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public UnitResponse updateUnit(@PathVariable UUID id, @Valid @RequestBody UnitRequest r) {
        return service.updateUnit(id, r);
    }

    @DeleteMapping("/units/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public void deleteUnit(@PathVariable UUID id) {
        service.deleteUnit(id);
    }
}
