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

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
    public Map<String, Object> dashboard() {
        return service.dashboard();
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
