package com.rentease.lookup;

import com.rentease.lookup.LookupService.LookupRequest;
import com.rentease.lookup.LookupService.LookupResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/lookups")
public class LookupController {

    private final LookupService service;

    public LookupController(LookupService service) {
        this.service = service;
    }

    @GetMapping
    public List<LookupResponse> list(@RequestParam(required = false) LookupCategory category) {
        return service.list(category).stream().map(LookupResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public LookupResponse create(@Valid @RequestBody LookupRequest r) {
        return LookupResponse.from(service.create(r));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public LookupResponse update(@PathVariable UUID id, @Valid @RequestBody LookupRequest r) {
        return LookupResponse.from(service.update(id, r));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
