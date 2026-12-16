package com.rentease.renter;

import com.rentease.common.PageResponse;
import com.rentease.renter.RenterService.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/renters")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
public class RenterController {

    private final RenterService service;

    public RenterController(RenterService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<RenterResponse> list(@RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return service.list(q, page, size);
    }

    @GetMapping("/all")
    public List<RenterResponse> all() {
        return service.all();
    }

    @GetMapping("/{id}")
    public RenterResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public RenterResponse create(@Valid @RequestBody RenterRequest r) {
        return service.create(r);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public RenterResponse update(@PathVariable UUID id, @Valid @RequestBody RenterRequest r) {
        return service.update(id, r);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }

    @PutMapping("/{id}/portal-account")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public RenterResponse portalAccount(@PathVariable UUID id, @Valid @RequestBody PortalAccountRequest r) {
        return service.setPortalAccount(id, r);
    }
}
