package com.rentease.maintenance;

import com.rentease.common.PageResponse;
import com.rentease.maintenance.MaintenanceService.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/maintenance-requests")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','MAINTENANCE')")
public class MaintenanceController {

    private final MaintenanceService service;

    public MaintenanceController(MaintenanceService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<MaintenanceResponse> list(@RequestParam(required = false) MaintenanceStatus status,
                                                  @RequestParam(required = false) MaintenancePriority priority,
                                                  @RequestParam(required = false) UUID buildingId,
                                                  @RequestParam(required = false) String q,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return service.list(status, priority, buildingId, q, page, size);
    }

    @GetMapping("/{id}")
    public MaintenanceResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public MaintenanceResponse create(@Valid @RequestBody CreateRequest r) {
        return service.create(r);
    }

    @PutMapping("/{id}")
    public MaintenanceResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest r) {
        return service.update(id, r);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
