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
    private final com.rentease.booking.BookingService bookings;
    private final com.rentease.notification.ReminderService reminders;
    private final com.rentease.alert.AlertService alerts;

    public DailyJobs(SubscriptionService subscriptions, OrganizationRepository organizations, TenantTx tenantTx,
                     LeaseService leases, BillingService billing, OrgSettingsService settings,
                     com.rentease.booking.BookingService bookings, com.rentease.notification.ReminderService reminders,
                     com.rentease.alert.AlertService alerts) {
        this.alerts = alerts;
        this.bookings = bookings;
        this.reminders = reminders;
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
        int[] messages = {0}, newAlerts = {0};
        for (Organization org : organizations.findByStatus(OrganizationStatus.ACTIVE)) {
            if (!org.isOperational(Instant.now())) continue;
            try {
                invoicesCreated += tenantTx.call(org.getId(), () -> {
                    leases.expireEnded(today);
                    int created = settings.current().isAutoGenerateInvoices() ? billing.generateDue(today).invoicesCreated() : 0;
                    billing.applyOverdue(today);
                    bookings.completePast(today);
                    return created;
                });
                messages[0] += tenantTx.call(org.getId(), () -> reminders.sendRentReminders(org.getId(), today));
                messages[0] += tenantTx.call(org.getId(), () -> {
                    var created = alerts.refresh(today);
                    newAlerts[0] += created.size();
                    return alerts.emailOwnerDigest(org.getId(), created);
                });
                orgs++;
            } catch (Exception e) {
                failures++;
                log.error("Daily job failed for organization {}", org.getId(), e);
            }
        }
        int subscriptionReminders = 0;
        try {
            subscriptionReminders = reminders.sendSubscriptionReminders(today);
        } catch (Exception e) {
            failures++;
            log.error("Subscription reminders failed", e);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("rentReminders", messages[0]);
        result.put("ownerAlertsCreated", newAlerts[0]);
        result.put("subscriptionReminders", subscriptionReminders);
        result.put("expiredSubscriptions", expiredSubs);
        result.put("organizationsProcessed", orgs);
        result.put("invoicesCreated", invoicesCreated);
        result.put("failures", failures);
        log.info("Daily jobs finished: {}", result);
        return result;
    }
}
