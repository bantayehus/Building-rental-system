package com.rentease.platform;

import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.organization.OrganizationStatus;
import com.rentease.platform.PlatformAdminService.*;
import com.rentease.platform.SubscriptionDtos.*;
import com.rentease.security.CurrentUser;
import com.rentease.setting.PlatformSetting;
import com.rentease.setting.PlatformSettingsService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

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

    public PlatformAdminController(PlatformAdminService admin, SubscriptionService subscriptions,
                                   SubscriptionPaymentRepository payments, PlatformSettingsService settings,
                                   com.rentease.jobs.DailyJobs jobs) {
        this.admin = admin;
        this.subscriptions = subscriptions;
        this.payments = payments;
        this.settings = settings;
        this.jobs = jobs;
    }

    public record ReviewRequest(String note) {}

    public record SettingDto(String key, String value, String description) {
        static SettingDto from(PlatformSetting s) { return new SettingDto(s.getKey(), s.getValue(), s.getDescription()); }
    }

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

    @GetMapping("/organizations/{id}")
    public Map<String, Object> organization(@PathVariable UUID id) {
        return admin.organizationDetail(id);
    }

    @PatchMapping("/organizations/{id}/status")
    public OrganizationSummary changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest r) {
        return OrganizationSummary.from(admin.changeStatus(id, r.status()));
    }

    @PostMapping("/organizations/{id}/extend")
    public OrganizationSummary extend(@PathVariable UUID id, @Valid @RequestBody ExtendRequest r) {
        return OrganizationSummary.from(admin.extend(id, r.subscriptionEndsOn()));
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

    /** Runs the nightly automation now (expiry, invoicing, overdue). */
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
