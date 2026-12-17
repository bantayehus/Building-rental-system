package com.rentease.notification;

import com.rentease.billing.Invoice;
import com.rentease.billing.InvoiceRepository;
import com.rentease.common.ApiException;
import com.rentease.common.Templates;
import com.rentease.notification.Notification.Channel;
import com.rentease.notification.NotificationService.Message;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import com.rentease.organization.OrganizationStatus;
import com.rentease.property.UnitKind;
import com.rentease.setting.OrgSettings;
import com.rentease.setting.OrgSettingsService;
import com.rentease.setting.PlatformSettingsService;
import com.rentease.user.AppUser;
import com.rentease.user.AppUserRepository;
import com.rentease.user.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Rent reminders to renters and subscription reminders to building owners, by SMS and email. */
@Service
public class ReminderService {

    private final InvoiceRepository invoices;
    private final OrgSettingsService orgSettings;
    private final PlatformSettingsService platform;
    private final OrganizationRepository organizations;
    private final AppUserRepository users;
    private final NotificationService notifications;

    public ReminderService(InvoiceRepository invoices, OrgSettingsService orgSettings, PlatformSettingsService platform,
                           OrganizationRepository organizations, AppUserRepository users, NotificationService notifications) {
        this.invoices = invoices;
        this.orgSettings = orgSettings;
        this.platform = platform;
        this.organizations = organizations;
        this.users = users;
        this.notifications = notifications;
    }

    /** Runs inside the organization's tenant: reminders before the due date and after it was missed. */
    @Transactional
    public int sendRentReminders(UUID orgId, LocalDate today) {
        OrgSettings s = orgSettings.current();
        if (!s.isRemindersEnabled()) return 0;
        Organization org = organizations.findById(orgId).orElseThrow();
        int sent = 0;
        for (int d : PlatformSettingsService.parseInts(s.getReminderDaysBefore())) {
            for (Invoice inv : invoices.findOpenDueOn(today.plusDays(d))) {
                sent += remind(org, s, inv, false, d, "before:" + d);
            }
        }
        for (int d : PlatformSettingsService.parseInts(s.getOverdueReminderDays())) {
            if (d <= 0) continue;
            for (Invoice inv : invoices.findOpenDueOn(today.minusDays(d))) {
                sent += remind(org, s, inv, true, d, "overdue:" + d);
            }
        }
        return sent;
    }

    /** Sends a reminder for one invoice now (from the invoice screen); returns how many messages went out. */
    @Transactional
    public int remindNow(UUID orgId, UUID invoiceId) {
        Invoice inv = invoices.findById(invoiceId).orElseThrow(() -> ApiException.notFound("Invoice"));
        if (inv.balance().signum() <= 0) throw ApiException.badRequest("NOTHING_DUE", "This invoice has nothing left to pay");
        if (!notifications.channelEnabled(Channel.SMS) && !notifications.channelEnabled(Channel.EMAIL)) {
            throw ApiException.badRequest("NOTIFICATIONS_OFF", "SMS and email are turned off. The system owner can turn them on in platform settings.");
        }
        Organization org = organizations.findById(orgId).orElseThrow();
        OrgSettings s = orgSettings.current();
        long late = ChronoUnit.DAYS.between(inv.getDueDate(), LocalDate.now());
        int n = remind(org, s, inv, late > 0, (int) Math.abs(late), null);
        if (n == 0) throw ApiException.badRequest("NO_CONTACT", "The renter has no phone or email that can be used, or the reminder type is turned off");
        return n;
    }

    private int remind(Organization org, OrgSettings s, Invoice inv, boolean overdue, int days, String dedupeSuffix) {
        var r = inv.getRenter();
        Map<String, Object> v = values(org, s, inv, overdue ? days : 0);
        String kind = overdue ? "RENT_OVERDUE" : "RENT_REMINDER";
        int n = 0;
        if (s.isRemindBySms()) {
            String body = Templates.render(overdue ? s.getOverdueSmsTemplate() : s.getReminderSmsTemplate(), v);
            if (notifications.send(new Message(org.getId(), Channel.SMS, r.getPhone(), null, body, kind, inv.getId(),
                    dedupeSuffix == null ? null : "rent:" + inv.getId() + ":" + dedupeSuffix + ":sms")) != null) n++;
        }
        if (s.isRemindByEmail() && r.getEmail() != null) {
            String subject = Templates.render(overdue ? s.getOverdueEmailSubject() : s.getReminderEmailSubject(), v);
            String body = Templates.render(overdue ? s.getOverdueEmailTemplate() : s.getReminderEmailTemplate(), v);
            if (notifications.send(new Message(org.getId(), Channel.EMAIL, r.getEmail(), subject, body, kind, inv.getId(),
                    dedupeSuffix == null ? null : "rent:" + inv.getId() + ":" + dedupeSuffix + ":email")) != null) n++;
        }
        return n;
    }

    static Map<String, Object> values(Organization org, OrgSettings s, Invoice inv, int daysOverdue) {
        Map<String, Object> v = new HashMap<>();
        v.put("renter_name", inv.getRenter().getFullName());
        v.put("amount", Templates.money(inv.balance()));
        v.put("total", Templates.money(inv.getTotal()));
        v.put("currency", s.getCurrency());
        v.put("due_date", Templates.date(inv.getDueDate()));
        v.put("invoice_number", inv.getInvoiceNumber());
        v.put("days_overdue", daysOverdue == 1 ? "1 day" : daysOverdue + " days");
        v.put("organization", org.getName());
        v.put("organization_phone", org.getPhone() == null ? "" : org.getPhone());
        v.put("period", inv.getPeriodStart() == null ? "-" : Templates.date(inv.getPeriodStart()) + " to " + Templates.date(inv.getPeriodEnd()));
        if (inv.getLease() != null) {
            var u = inv.getLease().getUnit();
            v.put("unit", u.getKind() == UnitKind.WHOLE_FLOOR ? u.getFloor().getName() : "unit " + u.getUnitNumber());
            v.put("building", u.getBuilding().getName());
        } else {
            v.put("unit", "invoice " + inv.getInvoiceNumber());
            v.put("building", org.getName());
        }
        return v;
    }

    // ---------- Subscription reminders (platform level) ----------

    /** Reminds owners whose subscription ends in one of the configured numbers of days. */
    @Transactional
    public int sendSubscriptionReminders(LocalDate today) {
        List<Integer> days = platform.getIntList(PlatformSettingsService.REMINDER_DAYS);
        if (days.isEmpty()) return 0;
        int sent = 0;
        for (Organization org : organizations.findByStatus(OrganizationStatus.ACTIVE)) {
            if (org.getSubscriptionEndsAt() == null) continue;
            LocalDate end = org.getSubscriptionEndsAt().atZone(ZoneId.systemDefault()).toLocalDate();
            long left = ChronoUnit.DAYS.between(today, end);
            if (!days.contains((int) left)) continue;
            sent += remindOwner(org, end, left, "sub:" + org.getId() + ":" + end + ":" + left);
        }
        return sent;
    }

    private int remindOwner(Organization org, LocalDate end, long left, String dedupe) {
        AppUser owner = users.findFirstByOrgIdAndRoleOrderByCreatedAtAsc(org.getId(), Role.OWNER).orElse(null);
        if (owner == null) return 0;
        Map<String, Object> v = new HashMap<>();
        v.put("owner_name", owner.getFullName());
        v.put("organization", org.getName());
        v.put("end_date", Templates.date(end));
        v.put("days_left", left);
        v.put("system_name", platform.get(PlatformSettingsService.SYSTEM_NAME, "RentEase"));
        v.put("platform_signatory", platform.get(PlatformSettingsService.CONTRACT_SIGNATORY, ""));
        v.put("currency", org.getPlan() == null ? "ETB" : org.getPlan().getCurrency());
        v.put("period_amount", Templates.money(org.periodCharge()));
        v.put("billing_period", Templates.period(org.getBillingPeriodMonths()));
        int n = 0;
        String phone = owner.getPhone() != null ? owner.getPhone() : org.getPhone();
        if (notifications.send(new Message(org.getId(), Channel.SMS, phone, null,
                Templates.render(platform.get(PlatformSettingsService.REMINDER_SMS, ""), v), "SUBSCRIPTION_REMINDER",
                org.getId(), dedupe + ":sms")) != null) n++;
        String email = owner.getEmail() != null ? owner.getEmail() : org.getEmail();
        if (notifications.send(new Message(org.getId(), Channel.EMAIL, email,
                Templates.render(platform.get(PlatformSettingsService.REMINDER_EMAIL_SUBJECT, ""), v),
                Templates.render(platform.get(PlatformSettingsService.REMINDER_EMAIL, ""), v), "SUBSCRIPTION_REMINDER",
                org.getId(), dedupe + ":email")) != null) n++;
        return n;
    }

    /** Sends a test message so the system owner can check the SMS / email settings. */
    public Notification test(Channel channel, String to) {
        if (!notifications.channelEnabled(channel)) {
            throw ApiException.badRequest("CHANNEL_OFF", (channel == Channel.SMS ? "SMS" : "Email") + " sending is turned off. Turn it on and save first.");
        }
        String recipient = channel == Channel.SMS ? platform.phone(to) : to.trim();
        String name = platform.get(PlatformSettingsService.SYSTEM_NAME, "RentEase");
        return notifications.send(new Message(null, channel, recipient, name + " test message",
                "This is a test message from " + name + ". If you received it, " + (channel == Channel.SMS ? "SMS" : "email") + " sending works.",
                "TEST", null, null));
    }
}
