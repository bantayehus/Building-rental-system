package com.rentease.lease;

import com.rentease.common.PageResponse;
import com.rentease.lease.LeaseDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/leases")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
public class LeaseController {

    private final LeaseService service;

    public LeaseController(LeaseService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<LeaseResponse> list(@RequestParam(required = false) LeaseStatus status,
                                            @RequestParam(required = false) UUID renterId,
                                            @RequestParam(required = false) UUID buildingId,
                                            @RequestParam(required = false) String q,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return service.list(status, renterId, buildingId, q, page, size);
    }

    @GetMapping("/{id}")
    public LeaseResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public LeaseResponse create(@Valid @RequestBody LeaseRequest r) {
        return service.create(r);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public LeaseResponse update(@PathVariable UUID id, @Valid @RequestBody LeaseRequest r) {
        return service.update(id, r);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public LeaseResponse activate(@PathVariable UUID id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/terminate")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public LeaseResponse terminate(@PathVariable UUID id, @Valid @RequestBody TerminateRequest r) {
        return service.terminate(id, r);
    }

    @GetMapping("/{id}/agreement")
    public AgreementResponse agreement(@PathVariable UUID id) {
        return service.agreement(id);
    }

    @PostMapping("/{id}/sign")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public LeaseResponse sign(@PathVariable UUID id, @Valid @RequestBody SignRequest r) {
        return service.sign(id, r);
    }

    @PostMapping("/{id}/renew")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public LeaseResponse renew(@PathVariable UUID id, @Valid @RequestBody RenewRequest r) {
        return service.renew(id, r);
    }
}
