package com.rentease.alert;

import com.rentease.alert.AlertService.*;
import com.rentease.common.PageResponse;
import com.rentease.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The bell: alerts for the building owner and office staff, with "Send email" and "Leave" actions. */
@RestController
@RequestMapping("/api/v1/alerts")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
public class AlertController {

    /**
     * Alerts are rebuilt whenever they are read, so a new invoice or payment shows at once. Calls for the same
     * organization (the bell and the dashboard load together) run one after the other, never twice at once.
     */
    private final Map<UUID, Object> locks = new ConcurrentHashMap<>();

    private final AlertService service;

    public AlertController(AlertService service) {
        this.service = service;
    }

    private void refresh() {
        synchronized (locks.computeIfAbsent(CurrentUser.orgId(), k -> new Object())) {
            try {
                service.refresh(LocalDate.now());
            } catch (DataIntegrityViolationException | ObjectOptimisticLockingFailureException e) {
                // The nightly job created the same alert at the same moment; nothing to do.
            }
        }
    }

    /** view = open (default), done or all; type = RENT_DUE, RENT_OVERDUE or LEASE_ENDING. */
    @GetMapping
    public PageResponse<AlertResponse> list(@RequestParam(defaultValue = "open") String view,
                                            @RequestParam(required = false) OwnerAlert.Type type,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        refresh();
        return service.list(view, type, page, size);
    }

    @GetMapping("/summary")
    public AlertSummary summary() {
        refresh();
        return service.summary();
    }

    /** Rebuilds the alerts now, e.g. after changing the alert settings. */
    @PostMapping("/refresh")
    public AlertSummary refreshNow() {
        refresh();
        return service.summary();
    }

    @GetMapping("/{id}")
    public AlertResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    /** The email that "Send email" will send, filled in from the templates in Settings. */
    @GetMapping("/{id}/email")
    public EmailDraft draft(@PathVariable UUID id) {
        return service.draft(CurrentUser.orgId(), id);
    }

    @PostMapping("/{id}/email")
    public AlertResponse sendEmail(@PathVariable UUID id, @Valid @RequestBody SendEmailRequest r) {
        return service.sendEmail(CurrentUser.orgId(), CurrentUser.get().userId(), id, r);
    }

    /** "Leave": close the alert without emailing. */
    @PostMapping("/{id}/dismiss")
    public AlertResponse dismiss(@PathVariable UUID id) {
        return service.dismiss(CurrentUser.get().userId(), id);
    }

    @PostMapping("/{id}/reopen")
    public AlertResponse reopen(@PathVariable UUID id) {
        return service.reopen(id);
    }

    @PostMapping("/{id}/read")
    public AlertResponse read(@PathVariable UUID id) {
        return service.markRead(id);
    }

    @PostMapping("/read-all")
    public Map<String, Object> readAll() {
        return Map.of("updated", service.markAllRead());
    }
}
