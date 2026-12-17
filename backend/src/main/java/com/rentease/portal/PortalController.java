package com.rentease.portal;

import com.rentease.billing.BillingDtos.InvoiceResponse;
import com.rentease.billing.BillingDtos.PaymentResponse;
import com.rentease.billing.BillingService;
import com.rentease.billing.InvoiceRepository;
import com.rentease.billing.RentPaymentRepository;
import com.rentease.common.ApiException;
import com.rentease.lease.Lease;
import com.rentease.lease.LeaseDtos.LeaseResponse;
import com.rentease.lease.LeaseRepository;
import com.rentease.lease.LeaseStatus;
import com.rentease.maintenance.MaintenancePriority;
import com.rentease.maintenance.MaintenanceService;
import com.rentease.maintenance.MaintenanceService.MaintenanceResponse;
import com.rentease.renter.Renter;
import com.rentease.renter.RenterService;
import com.rentease.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The renter's self-service portal. Every query is limited to the signed-in renter's own records. */
@RestController
@RequestMapping("/api/v1/portal")
public class PortalController {

    private final RenterService renters;
    private final LeaseRepository leases;
    private final InvoiceRepository invoices;
    private final RentPaymentRepository payments;
    private final BillingService billing;
    private final MaintenanceService maintenance;
    private final com.rentease.lease.LeaseService leaseService;

    public PortalController(RenterService renters, LeaseRepository leases, InvoiceRepository invoices,
                            RentPaymentRepository payments, BillingService billing, MaintenanceService maintenance,
                            com.rentease.lease.LeaseService leaseService) {
        this.leaseService = leaseService;
        this.renters = renters;
        this.leases = leases;
        this.invoices = invoices;
        this.payments = payments;
        this.billing = billing;
        this.maintenance = maintenance;
    }

    public record PortalRequest(@NotNull UUID leaseId, @NotBlank @Size(max = 200) String title,
                                @Size(max = 2000) String description, @Size(max = 80) String category,
                                MaintenancePriority priority) {}

    private UUID renterId() {
        UUID id = CurrentUser.get().renterId();
        if (id == null) throw ApiException.forbidden("This account is not linked to a renter");
        return id;
    }

    @GetMapping("/summary")
    @Transactional(readOnly = true)
    public Map<String, Object> summary() {
        Renter r = renters.renter(renterId());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("renter", renters.get(r.getId()));
        out.put("outstanding", invoices.sumOutstandingForRenter(r.getId()));
        out.put("activeLeases", leases.findByRenterIdOrderByStartDateDesc(r.getId()).stream()
                .filter(l -> l.getStatus() == LeaseStatus.ACTIVE).map(LeaseResponse::from).toList());
        return out;
    }

    @GetMapping("/leases")
    @Transactional(readOnly = true)
    public List<LeaseResponse> leases() {
        return leases.findByRenterIdOrderByStartDateDesc(renterId()).stream().map(LeaseResponse::from).toList();
    }

    @GetMapping("/invoices")
    @Transactional(readOnly = true)
    public List<InvoiceResponse> invoices() {
        return invoices.findByRenterIdOrderByIssueDateDesc(renterId()).stream().map(i -> InvoiceResponse.from(i, null)).toList();
    }

    /** The renter's own lease agreement letter. */
    @GetMapping("/leases/{id}/agreement")
    @Transactional(readOnly = true)
    public com.rentease.lease.LeaseDtos.AgreementResponse agreement(@PathVariable UUID id) {
        var l = leaseService.lease(id);
        if (!l.getRenter().getId().equals(renterId()) || l.getStatus() == LeaseStatus.DRAFT) throw ApiException.notFound("Lease");
        return leaseService.agreement(id);
    }

    @GetMapping("/invoices/{id}")
    @Transactional(readOnly = true)
    public InvoiceResponse invoice(@PathVariable UUID id) {
        InvoiceResponse inv = billing.getInvoice(id);
        if (!inv.renterId().equals(renterId())) throw ApiException.notFound("Invoice");
        return inv;
    }

    @GetMapping("/payments")
    @Transactional(readOnly = true)
    public List<PaymentResponse> payments() {
        return payments.findByRenterIdOrderByPaidOnDesc(renterId()).stream().map(PaymentResponse::from).toList();
    }

    @GetMapping("/maintenance-requests")
    public List<MaintenanceResponse> requests() {
        return maintenance.forRenter(renterId());
    }

    @PostMapping("/maintenance-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public MaintenanceResponse create(@Valid @RequestBody PortalRequest r) {
        Lease lease = leases.findById(r.leaseId())
                .filter(l -> l.getRenter().getId().equals(renterId()) && l.getStatus() == LeaseStatus.ACTIVE)
                .orElseThrow(() -> ApiException.badRequest("INVALID_LEASE", "Choose one of your active leases"));
        return MaintenanceResponse.from(maintenance.createForRenter(lease.getUnit(), lease.getRenter(), r.title(),
                r.description(), r.category(), r.priority()));
    }
}
