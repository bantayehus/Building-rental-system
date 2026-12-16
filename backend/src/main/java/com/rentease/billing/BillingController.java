package com.rentease.billing;

import com.rentease.billing.BillingDtos.*;
import com.rentease.common.PageResponse;
import com.rentease.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
public class BillingController {

    private final BillingService billing;

    public BillingController(BillingService billing) {
        this.billing = billing;
    }

    @GetMapping("/invoices")
    public PageResponse<InvoiceResponse> invoices(@RequestParam(required = false) InvoiceStatus status,
                                                  @RequestParam(required = false) UUID renterId,
                                                  @RequestParam(required = false) UUID leaseId,
                                                  @RequestParam(required = false) UUID buildingId,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                  @RequestParam(required = false) String q,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return billing.listInvoices(status, renterId, leaseId, buildingId, from, to, q, page, size);
    }

    @GetMapping("/invoices/{id}")
    public InvoiceResponse invoice(@PathVariable UUID id) {
        return billing.getInvoice(id);
    }

    @PostMapping("/invoices")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
    public InvoiceResponse create(@Valid @RequestBody ManualInvoiceRequest r) {
        return billing.createManual(r);
    }

    /** Issues all invoices due up to the given date (today by default) and refreshes overdue status. */
    @PostMapping("/invoices/generate")
    public GenerateResult generate(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        GenerateResult result = billing.generateDue(asOf == null ? LocalDate.now() : asOf);
        billing.applyOverdue(LocalDate.now());
        return result;
    }

    @PostMapping("/invoices/{id}/void")
    public InvoiceResponse voidInvoice(@PathVariable UUID id, @RequestBody(required = false) Map<String, String> body) {
        return billing.voidInvoice(id, body == null ? null : body.get("reason"));
    }

    @GetMapping("/payments")
    public PageResponse<PaymentResponse> payments(@RequestParam(required = false) UUID renterId,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                  @RequestParam(required = false) String q,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return billing.listPayments(renterId, from, to, q, page, size);
    }

    @GetMapping("/payments/{id}")
    public PaymentResponse payment(@PathVariable UUID id) {
        return billing.getPayment(id);
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse recordPayment(@Valid @RequestBody PaymentRequest r) {
        return billing.recordPayment(r, CurrentUser.get().userId());
    }

    @DeleteMapping("/payments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER','ACCOUNTANT')")
    public void reverse(@PathVariable UUID id) {
        billing.reversePayment(id);
    }
}
