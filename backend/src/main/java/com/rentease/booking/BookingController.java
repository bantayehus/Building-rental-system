package com.rentease.booking;

import com.rentease.booking.BookingService.*;
import com.rentease.common.PageResponse;
import com.rentease.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
public class BookingController {

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<BookingResponse> list(@RequestParam(required = false) UUID unitId,
                                              @RequestParam(required = false) UUID buildingId,
                                              @RequestParam(required = false) BookingStatus status,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                              @RequestParam(required = false) String q,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return service.list(unitId, buildingId, status, from, to, q, page, size);
    }

    /** The space's price for the given dates/times, before any negotiated discount. */
    @GetMapping("/quote")
    public PriceQuote quote(@RequestParam UUID unitId,
                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate eventDate,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime startTime,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime endTime,
                            @RequestParam(required = false) BigDecimal quantity) {
        return service.quote(unitId, eventDate, endDate, startTime, endTime, quantity);
    }

    @GetMapping("/{id}")
    public BookingResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public BookingResponse create(@Valid @RequestBody BookingRequest r) {
        return service.create(r, CurrentUser.get().userId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public BookingResponse update(@PathVariable UUID id, @Valid @RequestBody BookingRequest r) {
        return service.update(id, r);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public BookingResponse cancel(@PathVariable UUID id, @RequestBody(required = false) CancelRequest r) {
        return service.cancel(id, r);
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public BookingResponse complete(@PathVariable UUID id) {
        return service.complete(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
