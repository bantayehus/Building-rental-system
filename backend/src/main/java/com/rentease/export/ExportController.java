package com.rentease.export;

import com.rentease.common.ApiException;
import com.rentease.export.ExportService.Filters;
import com.rentease.export.ExportService.Type;
import com.rentease.property.UnitKind;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

/** Downloads: /api/v1/exports/units?status=NOT_RENTED&buildingId=...&format=xlsx */
@RestController
@RequestMapping("/api/v1/exports")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
public class ExportController {

    private final ExportService service;

    public ExportController(ExportService service) {
        this.service = service;
    }

    @GetMapping("/{type}")
    public ResponseEntity<byte[]> export(@PathVariable String type,
                                         @RequestParam(defaultValue = "xlsx") String format,
                                         @RequestParam(required = false) UUID buildingId,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) UnitKind kind,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                         @RequestParam(required = false) String month) {
        Type t;
        try {
            t = Type.valueOf(type.trim().toUpperCase().replace('-', '_'));
        } catch (IllegalArgumentException e) {
            throw ApiException.notFound("Report");
        }
        if (month != null && !month.isBlank() && !month.matches("\\d{4}-\\d{2}")) {
            throw ApiException.badRequest("INVALID_MONTH", "Month must look like 2026-01");
        }
        Table table = service.build(t, new Filters(buildingId, status, kind, from, to, month));
        boolean csv = "csv".equalsIgnoreCase(format);
        byte[] body = csv ? TableWriter.csv(table) : TableWriter.xlsx(table);
        String name = type.toLowerCase() + (status == null || status.isBlank() ? "" : "-" + status.toLowerCase())
                + (month == null || month.isBlank() ? "" : "-" + month) + "-" + LocalDate.now() + (csv ? ".csv" : ".xlsx");
        return ResponseEntity.ok()
                .contentType(csv ? new MediaType("text", "csv", StandardCharsets.UTF_8)
                        : MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .body(body);
    }
}
