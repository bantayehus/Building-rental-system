package com.rentease.lease;

import com.rentease.lease.LeaseDtos.RentalQuote;
import com.rentease.lease.LeaseDtos.RentalRequest;
import com.rentease.lease.LeaseDtos.RentalResponse;
import com.rentease.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/rentals")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
public class RentalController {

    private final RentalService service;

    public RentalController(RentalService service) {
        this.service = service;
    }

    /** Preview: total paid at signing, paid-until date and the next payment. Saves nothing. */
    @PostMapping("/quote")
    public RentalQuote quote(@Valid @RequestBody RentalRequest r) {
        return service.quote(r);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RentalResponse create(@Valid @RequestBody RentalRequest r) {
        return service.create(r, CurrentUser.get().userId());
    }
}
