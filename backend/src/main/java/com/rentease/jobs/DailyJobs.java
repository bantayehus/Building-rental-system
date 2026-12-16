package com.rentease.jobs;

import com.rentease.billing.BillingService;
import com.rentease.lease.LeaseService;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import com.rentease.organization.OrganizationStatus;
import com.rentease.platform.SubscriptionService;
import com.rentease.setting.OrgSettingsService;
import com.rentease.tenancy.TenantTx;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Nightly automation. Each organization runs in its own tenant and transaction,
 * so one organization's failure never stops the others.
 */
@Component
public class DailyJobs {

    private static final Logger log = LoggerFactory.getLogger(DailyJobs.class);

    private final SubscriptionService subscriptions;
    private final OrganizationRepository organizations;
    private final TenantTx tenantTx;
    private final LeaseService leases;
    private final BillingService billing;
    private final OrgSettingsService settings;

    public DailyJobs(SubscriptionService subscriptions, OrganizationRepository organizations, TenantTx tenantTx,
                     LeaseService leases, BillingService billing, OrgSettingsService settings) {
        this.subscriptions = subscriptions;
        this.organizations = organizations;
        this.tenantTx = tenantTx;
        this.leases = leases;
        this.billing = billing;
        this.settings = settings;
    }

    @Scheduled(cron = "${app.jobs.daily-cron}")
    public void scheduled() {
        runAll();
    }

    public Map<String, Object> runAll() {
        LocalDate today = LocalDate.now();
        int expiredSubs = subscriptions.expireSubscriptions();
        int orgs = 0, failures = 0, invoicesCreated = 0;
        for (Organization org : organizations.findByStatus(OrganizationStatus.ACTIVE)) {
            if (!org.isOperational(Instant.now())) continue;
            try {
                invoicesCreated += tenantTx.call(org.getId(), () -> {
                    leases.expireEnded(today);
                    int created = settings.current().isAutoGenerateInvoices() ? billing.generateDue(today).invoicesCreated() : 0;
                    billing.applyOverdue(today);
                    return created;
                });
                orgs++;
            } catch (Exception e) {
                failures++;
                log.error("Daily job failed for organization {}", org.getId(), e);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("expiredSubscriptions", expiredSubs);
        result.put("organizationsProcessed", orgs);
        result.put("invoicesCreated", invoicesCreated);
        result.put("failures", failures);
        log.info("Daily jobs finished: {}", result);
        return result;
    }
}
