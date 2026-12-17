package com.rentease.platform;

import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.contract.ContractService;
import com.rentease.contract.ContractService.BodyRequest;
import com.rentease.contract.ContractService.ContractResponse;
import com.rentease.contract.ContractService.SignRequest;
import com.rentease.organization.OnboardingService;
import com.rentease.organization.OnboardingService.OnboardRequest;
import com.rentease.organization.OrganizationStatus;
import com.rentease.platform.PlatformAdminService.*;
import com.rentease.platform.SubscriptionDtos.*;
import com.rentease.platform.SubscriptionService.SubmitPaymentCommand;
import com.rentease.security.CurrentUser;
import com.rentease.setting.PlatformSetting;
import com.rentease.setting.PlatformSettingsService;
import com.rentease.user.UserDtos.UserResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** System owner (super admin) API. Access is restricted to SUPER_ADMIN in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/platform")
public class PlatformAdminController {

    private final PlatformAdminService admin;
    private final SubscriptionService subscriptions;
    private final SubscriptionPaymentRepository payments;
    private final PlatformSettingsService settings;
    private final com.rentease.jobs.DailyJobs jobs;
    private final OnboardingService onboarding;
    private final ContractService contracts;

    public PlatformAdminController(PlatformAdminService admin, SubscriptionService subscriptions,
                                   SubscriptionPaymentRepository payments, PlatformSettingsService settings,
                                   com.rentease.jobs.DailyJobs jobs, OnboardingService onboarding, ContractService contracts) {
        this.admin = admin;
        this.subscriptions = subscriptions;
        this.payments = payments;
        this.settings = settings;
        this.jobs = jobs;
        this.onboarding = onboarding;
        this.contracts = contracts;
    }

    public record ReviewRequest(String note) {}

    public record SettingDto(String key, String value, String description, boolean secret) {
        static SettingDto from(PlatformSetting s) {
            return new SettingDto(s.getKey(), PlatformSettingsService.displayValue(s), s.getDescription(),
                    PlatformSettingsService.SECRET_KEYS.contains(s.getKey()));
        }
    }

    /** First payment taken when the owner is registered (cash, transfer...). */
    public record InitialPayment(@NotNull @Min(1) Integer months, @NotBlank String paymentMethod,
                                 @NotBlank String transactionId, LocalDate paymentDate, String payerName) {}

    /**
     * Registers a building owner. Optionally signs the contract at once (when it was signed on paper)
     * and records the first payment, so the owner can start working immediately.
     */
    public record RegisterOwnerRequest(@Valid @NotNull OnboardRequest owner, LocalDate contractSignedOn,
                                       String ownerSignatory, @Valid InitialPayment initialPayment) {}

    public record GenerateRequest(LocalDate startDate) {}

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        return admin.dashboard();
    }

    // ----- Organizations -----
    @GetMapping("/organizations")
    public PageResponse<OrganizationSummary> organizations(@RequestParam(required = false) OrganizationStatus status,
                                                           @RequestParam(required = false) String q,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(admin.organizations(status, q, page, size), OrganizationSummary::from);
    }

    @PostMapping("/organizations")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> register(@Valid @RequestBody RegisterOwnerRequest r) {
        // Check the first payment before anything is created, so a mistake does not leave a half-registered owner.
        InitialPayment first = r.initialPayment();
        if (first != null) {
            int period = r.owner().billingPeriodMonths();
            if (first.months() % period != 0) {
                throw com.rentease.common.ApiException.badRequest("INVALID_MONTHS", "Pay for whole billing periods of " + period + " month(s)");
            }
            if (payments.existsByTransactionIdIgnoreCase(first.transactionId().trim())) {
                throw com.rentease.common.ApiException.conflict("DUPLICATE_TRANSACTION_ID", "This transaction ID has already been used");
            }
            if (r.contractSignedOn() == null && settings.getBool(PlatformSettingsService.CONTRACT_REQUIRED, true)) {
                throw com.rentease.common.ApiException.badRequest("CONTRACT_NOT_SIGNED", "Enter the contract signing date to record a payment");
            }
        }
        if (r.contractSignedOn() != null && r.contractSignedOn().isAfter(LocalDate.now())) {
            throw com.rentease.common.ApiException.badRequest("FUTURE_DATE", "The signing date cannot be in the future");
        }
        var org = onboarding.onboard(r.owner());
        if (r.contractSignedOn() != null) {
            contracts.sign(org.getId(), new SignRequest(r.contractSignedOn(), r.ownerSignatory(), null), false);
        }
        if (r.initialPayment() != null) {
            InitialPayment p = r.initialPayment();
            subscriptions.recordByAdmin(org.getId(), new SubmitPaymentCommand(SubscriptionPaymentKind.SUBSCRIPTION,
                    p.months(), null, p.transactionId(), p.paymentMethod(), p.payerName(), p.paymentDate(),
                    "Initial payment at registration"), null, CurrentUser.get().userId());
        }
        return admin.organizationDetail(org.getId());
    }

    @GetMapping("/organizations/{id}")
    public Map<String, Object> organization(@PathVariable UUID id) {
        return admin.organizationDetail(id);
    }

    @PutMapping("/organizations/{id}/terms")
    public OrganizationSummary updateTerms(@PathVariable UUID id, @Valid @RequestBody TermsRequest r) {
        return OrganizationSummary.from(admin.updateTerms(id, r));
    }

    @PutMapping("/organizations/{id}/owner")
    public UserResponse updateOwner(@PathVariable UUID id, @Valid @RequestBody OwnerRequest r) {
        return UserResponse.from(admin.updateOwner(id, r));
    }

    @PatchMapping("/organizations/{id}/status")
    public OrganizationSummary changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest r) {
        return OrganizationSummary.from(admin.changeStatus(id, r.status()));
    }

    @PostMapping("/organizations/{id}/extend")
    public OrganizationSummary extend(@PathVariable UUID id, @Valid @RequestBody ExtendRequest r) {
        return OrganizationSummary.from(admin.extend(id, r.subscriptionEndsOn()));
    }

    @GetMapping("/organizations/{id}/quote")
    public Map<String, Object> quote(@PathVariable UUID id,
                                     @RequestParam(defaultValue = "SUBSCRIPTION") SubscriptionPaymentKind kind,
                                     @RequestParam(required = false) Integer months,
                                     @RequestParam(required = false) Integer extraBuildings) {
        return subscriptions.quote(id, kind, months, extraBuildings);
    }

    /** Records a payment the system owner received directly; it is approved immediately. */
    @PostMapping(value = "/organizations/{id}/payments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse recordPayment(@PathVariable UUID id,
                                         @RequestParam(defaultValue = "SUBSCRIPTION") SubscriptionPaymentKind kind,
                                         @RequestParam(required = false) Integer months,
                                         @RequestParam(required = false) Integer extraBuildings,
                                         @RequestParam String transactionId,
                                         @RequestParam String paymentMethod,
                                         @RequestParam(required = false) String payerName,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paymentDate,
                                         @RequestParam(required = false) String note,
                                         @RequestPart(value = "receipt", required = false) MultipartFile receipt) {
        var cmd = new SubmitPaymentCommand(kind, months, extraBuildings, transactionId, paymentMethod, payerName, paymentDate, note);
        return PaymentResponse.from(subscriptions.recordByAdmin(id, cmd, receipt, CurrentUser.get().userId()));
    }

    // ----- Contracts -----
    @GetMapping("/organizations/{id}/contracts")
    public List<ContractResponse> contracts(@PathVariable UUID id) {
        return contracts.list(id);
    }

    /** Prepares (or refreshes) the draft contract from the current terms and template. */
    @PostMapping("/organizations/{id}/contracts/generate")
    public ContractResponse generate(@PathVariable UUID id, @RequestBody(required = false) GenerateRequest r) {
        return ContractResponse.from(contracts.generate(id, r == null ? null : r.startDate()));
    }

    @PostMapping("/organizations/{id}/contracts/sign")
    public ContractResponse sign(@PathVariable UUID id, @Valid @RequestBody SignRequest r) {
        return ContractResponse.from(contracts.sign(id, r, false));
    }

    @GetMapping("/contracts/{contractId}")
    public ContractResponse contract(@PathVariable UUID contractId) {
        return contracts.get(contractId);
    }

    @PutMapping("/contracts/{contractId}")
    public ContractResponse updateContract(@PathVariable UUID contractId, @Valid @RequestBody BodyRequest r) {
        return ContractResponse.from(contracts.updateBody(contractId, r));
    }

    // ----- Subscription payments -----
    @GetMapping("/subscription-payments")
    public PageResponse<PaymentResponse> payments(@RequestParam(required = false) SubscriptionPaymentStatus status,
                                                  @RequestParam(required = false) String q,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        var result = payments.search(status, Pages.like(q), Pages.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(result, PaymentResponse::from);
    }

    @PostMapping("/subscription-payments/{id}/approve")
    public PaymentResponse approve(@PathVariable UUID id, @RequestBody(required = false) ReviewRequest r) {
        return PaymentResponse.from(subscriptions.approve(id, CurrentUser.get().userId(), r == null ? null : r.note()));
    }

    @PostMapping("/subscription-payments/{id}/reject")
    public PaymentResponse reject(@PathVariable UUID id, @RequestBody ReviewRequest r) {
        return PaymentResponse.from(subscriptions.reject(id, CurrentUser.get().userId(), r.note()));
    }

    // ----- Plans -----
    @GetMapping("/plans")
    public List<PlanResponse> plans() {
        return PlatformAdminService.toResponses(admin.plans());
    }

    @PostMapping("/plans")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanResponse createPlan(@Valid @RequestBody PlanRequest r) {
        return PlanResponse.from(admin.savePlan(null, r));
    }

    @PutMapping("/plans/{id}")
    public PlanResponse updatePlan(@PathVariable UUID id, @Valid @RequestBody PlanRequest r) {
        return PlanResponse.from(admin.savePlan(id, r));
    }

    @DeleteMapping("/plans/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePlan(@PathVariable UUID id) {
        admin.deletePlan(id);
    }

    /** Runs the nightly automation now (expiry, invoicing, overdue, reminders). */
    @PostMapping("/jobs/run-daily")
    public Map<String, Object> runDaily() {
        return jobs.runAll();
    }

    // ----- Platform settings -----
    @GetMapping("/settings")
    public List<SettingDto> settings() {
        return settings.all().stream().map(SettingDto::from).toList();
    }

    @PutMapping("/settings")
    public List<SettingDto> updateSettings(@RequestBody Map<String, String> values) {
        return settings.update(values).stream().map(SettingDto::from).toList();
    }
}
