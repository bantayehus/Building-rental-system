package com.rentease.dashboard;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class DashboardController {

    private final DashboardService service;
    private final CollectionReportService collection;

    public DashboardController(DashboardService service, CollectionReportService collection) {
        this.service = service;
        this.collection = collection;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
    public Map<String, Object> dashboard(@RequestParam(required = false) java.util.UUID buildingId) {
        return service.dashboard(buildingId);
    }

    /** Paid / not paid for a month, per lease. */
    @GetMapping("/reports/collection")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
    public CollectionReportService.Report collection(@RequestParam(required = false) String month,
                                                     @RequestParam(required = false) java.util.UUID buildingId,
                                                     @RequestParam(required = false) CollectionReportService.CollectionStatus status) {
        return collection.report(month == null || month.isBlank() ? YearMonth.now() : YearMonth.parse(month), buildingId, status);
    }

    @GetMapping("/reports/income")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
    public Map<String, Object> income(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        YearMonth now = YearMonth.now();
        return service.incomeStatement(from == null ? now.atDay(1) : from, to == null ? now.atEndOfMonth() : to);
    }

    @GetMapping("/reports/arrears")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
    public Map<String, Object> arrears() {
        return service.arrears();
    }

    @GetMapping("/reports/rent-roll")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
    public List<Map<String, Object>> rentRoll() {
        return service.rentRoll();
    }
}
