package com.rentease.alert;

import com.rentease.alert.OwnerAlert.Status;
import com.rentease.alert.OwnerAlert.Type;
import com.rentease.billing.Invoice;
import com.rentease.billing.InvoiceRepository;
import com.rentease.billing.InvoiceStatus;
import com.rentease.common.ApiException;
import com.rentease.common.PageResponse;
import com.rentease.common.Templates;
import com.rentease.lease.Lease;
import com.rentease.lease.LeaseRepository;
import com.rentease.lease.LeaseStatus;
import com.rentease.notification.Notification;
import com.rentease.notification.Notification.Channel;
import com.rentease.notification.NotificationService;
import com.rentease.notification.ReminderService;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import com.rentease.property.Unit;
import com.rentease.property.UnitKind;
import com.rentease.setting.OrgSettings;
import com.rentease.setting.OrgSettingsService;
import com.rentease.user.AppUser;
import com.rentease.user.AppUserRepository;
import com.rentease.user.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Creates and manages the building owner's in-app alerts. Alerts are created by the nightly job and refreshed
 * whenever the bell is opened, so they are always current. Creating them is idempotent (one alert per
 * renter payment, overdue invoice or lease end), and an alert closes itself once the rent is paid.
 */
@Service
public class AlertService {

    public static final Set<Status> OPEN = EnumSet.of(Status.NEW, Status.READ);
    public static final Set<Status> DONE = EnumSet.of(Status.EMAILED, Status.DISMISSED, Status.RESOLVED);

    private final OwnerAlertRepository alerts;
    private final InvoiceRepository invoices;
    private final LeaseRepository leases;
    private final OrgSettingsService settings;
    private final OrganizationRepository organizations;
    private final AppUserRepository users;
    private final NotificationService notifications;

    public AlertService(OwnerAlertRepository alerts, InvoiceRepository invoices, LeaseRepository leases,
                        OrgSettingsService settings, OrganizationRepository organizations, AppUserRepository users,
                        NotificationService notifications) {
        this.alerts = alerts;
        this.invoices = invoices;
        this.leases = leases;
        this.settings = settings;
        this.organizations = organizations;
        this.users = users;
        this.notifications = notifications;
    }

    // ---------- Creating and closing alerts ----------

    /** Creates missing alerts and closes those no longer needed. Returns the alerts created now. */
    @Transactional
    public List<OwnerAlert> refresh(LocalDate today) {
        OrgSettings s = settings.current();
        List<OwnerAlert> created = new ArrayList<>();
        closeFinished(today, s);
        if (!s.isAlertsEnabled()) return created;

        LocalDate window = today.plusDays(Math.max(0, s.getAlertDaysBefore()));
        // 1. Rent invoices (and other invoices) due within the next N days.
        for (Invoice inv : invoices.findOpenDueBetween(today, window)) {
            upsert(created, Type.RENT_DUE, dueKey(inv), inv.getLease(), inv, inv.getDueDate(), inv.balance());
        }
        // 2. Rent periods coming up that have no invoice yet (e.g. lead days shorter than the alert days).
        for (Lease l : leases.findByStatus(LeaseStatus.ACTIVE)) {
            boolean first = l.getInvoicedUntil() == null;
            LocalDate next = first ? l.getStartDate() : l.getInvoicedUntil().plusDays(1);
            if (next.isAfter(l.getEndDate())) continue;
            LocalDate due = first && l.getInitialMonths() != null ? next : next.plusDays(s.getPaymentDueDays());
            if (due.isBefore(today) || due.isAfter(window)) continue;
            int months = first ? l.firstPeriodMonths() : l.getBillingCycleMonths();
            upsert(created, Type.RENT_DUE, "due:lease:" + l.getId() + ":" + due, l, null, due,
                    l.getMonthlyRent().multiply(BigDecimal.valueOf(months)));
        }
        // 3. Rent that was not paid on time.
        if (s.isAlertOverdue()) {
            for (Invoice inv : invoices.findOpenDueBetween(today.minusYears(5), today.minusDays(1))) {
                upsert(created, Type.RENT_OVERDUE, "overdue:inv:" + inv.getId(), inv.getLease(), inv, inv.getDueDate(), inv.balance());
            }
        }
        // 4. Leases ending soon, so the owner can renew or find a new renter.
        if (s.isAlertLeaseEnding()) {
            for (Lease l : leases.findActiveEndingBetween(today, today.plusDays(s.getLeaseExpiryAlertDays()))) {
                upsert(created, Type.LEASE_ENDING, "ending:" + l.getId() + ":" + l.getEndDate(), l, null, l.getEndDate(), l.getMonthlyRent());
            }
        }
        return created;
    }

    /** Rent invoices share a key with the upcoming-period alert of the same lease and due date. */
    private static String dueKey(Invoice inv) {
        return inv.getLease() != null && inv.getPeriodStart() != null
                ? "due:lease:" + inv.getLease().getId() + ":" + inv.getDueDate()
                : "due:inv:" + inv.getId();
    }

    private void upsert(List<OwnerAlert> created, Type type, String key, Lease lease, Invoice inv, LocalDate date, BigDecimal amount) {
        OwnerAlert a = alerts.findByDedupeKey(key).orElse(null);
        if (a != null) {
            // The invoice was issued after the alert: link it so the owner sees the exact amount.
            if (a.getStatus().isOpen() && inv != null && a.getInvoice() == null) {
                a.setInvoice(inv);
                a.setAmount(inv.balance());
                a.setMessage(describe(type, inv.getRenter().getFullName(), lease, inv, date, amount));
            }
            return;
        }
        a = new OwnerAlert();
        a.setType(type);
        a.setDedupeKey(key);
        a.setLease(lease);
        a.setInvoice(inv);
        a.setRenter(inv != null ? inv.getRenter() : lease.getRenter());
        a.setDueDate(date);
        a.setAmount(inv != null ? inv.balance() : amount);
        a.setTitle(switch (type) {
            case RENT_DUE -> "Rent payment due soon";
            case RENT_OVERDUE -> "Rent overdue";
            case LEASE_ENDING -> "Lease ending soon";
        });
        a.setMessage(describe(type, a.getRenter().getFullName(), lease, inv, date, a.getAmount()));
        created.add(alerts.save(a));
    }

    private String describe(Type type, String renter, Lease lease, Invoice inv, LocalDate date, BigDecimal amount) {
        String currency = settings.current().getCurrency();
        String where = lease != null ? space(lease.getUnit()) + ", " + lease.getUnit().getBuilding().getName()
                : "invoice " + inv.getInvoiceNumber();
        return switch (type) {
            case RENT_DUE -> renter + " (" + where + ") must pay " + currency + " " + Templates.money(amount) + " by " + Templates.date(date) + ".";
            case RENT_OVERDUE -> renter + " (" + where + ") has not paid " + currency + " " + Templates.money(amount) + " that was due on " + Templates.date(date) + ".";
            case LEASE_ENDING -> "The lease of " + renter + " for " + where + " ends on " + Templates.date(date) + ".";
        };
    }

    /** Paid invoices, ended leases and passed dates close their open alerts automatically. */
    private void closeFinished(LocalDate today, OrgSettings s) {
        for (OwnerAlert a : alerts.findByStatusIn(OPEN)) {
            if (isFinished(a, today, s)) {
                a.setStatus(Status.RESOLVED);
                a.setActedAt(Instant.now());
            }
        }
    }

    private static boolean isFinished(OwnerAlert a, LocalDate today, OrgSettings s) {
        Invoice inv = a.getInvoice();
        if (inv != null && (inv.getStatus() == InvoiceStatus.VOID || inv.getStatus() == InvoiceStatus.PAID || inv.balance().signum() <= 0)) return true;
        Lease l = a.getLease();
        if (a.getType() != Type.RENT_OVERDUE && l != null && l.getStatus() != LeaseStatus.ACTIVE) return true;
        return switch (a.getType()) {
            // Once the date passes, the overdue alert takes over (when overdue alerts are on).
            case RENT_DUE -> a.getDueDate() != null && a.getDueDate().isBefore(today) && s.isAlertOverdue();
            case LEASE_ENDING -> l == null || !l.getEndDate().equals(a.getDueDate()) || a.getDueDate().isBefore(today);
            case RENT_OVERDUE -> false;
        };
    }

    // ---------- Reading ----------

    public record AlertResponse(UUID id, Type type, Status status, boolean open, String title, String message,
                                UUID renterId, String renterName, String renterEmail, String renterPhone,
                                UUID leaseId, String space, String buildingName, UUID invoiceId, String invoiceNumber,
                                LocalDate dueDate, Long daysLeft, BigDecimal amount, String currency,
                                Instant createdAt, Instant readAt, Instant actedAt, String actedByName, String emailedTo) {}

    public record AlertSummary(long open, long unread, long rentDue, long overdue, long leaseEnding) {}

    @Transactional(readOnly = true)
    public PageResponse<AlertResponse> list(String view, Type type, int page, int size) {
        Set<Status> statuses = switch (view == null ? "open" : view.toLowerCase()) {
            case "done" -> DONE;
            case "all" -> EnumSet.allOf(Status.class);
            default -> OPEN;
        };
        Sort sort = statuses == OPEN ? Sort.by("dueDate").ascending().and(Sort.by("createdAt").descending())
                : Sort.by(Sort.Order.desc("updatedAt"));
        var p = alerts.search(statuses, type, PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100), sort));
        Map<UUID, String> names = new HashMap<>();
        String currency = settings.current().getCurrency();
        return PageResponse.of(p, a -> toResponse(a, currency, names));
    }

    @Transactional(readOnly = true)
    public AlertSummary summary() {
        List<OwnerAlert> open = alerts.findByStatusIn(OPEN);
        return new AlertSummary(open.size(), open.stream().filter(a -> a.getStatus() == Status.NEW).count(),
                open.stream().filter(a -> a.getType() == Type.RENT_DUE).count(),
                open.stream().filter(a -> a.getType() == Type.RENT_OVERDUE).count(),
                open.stream().filter(a -> a.getType() == Type.LEASE_ENDING).count());
    }

    @Transactional(readOnly = true)
    public AlertResponse get(UUID id) {
        return toResponse(find(id), settings.current().getCurrency(), new HashMap<>());
    }

    private OwnerAlert find(UUID id) {
        return alerts.findById(id).orElseThrow(() -> ApiException.notFound("Alert"));
    }

    private AlertResponse toResponse(OwnerAlert a, String currency, Map<UUID, String> names) {
        var r = a.getRenter();
        Lease l = a.getLease();
        Invoice inv = a.getInvoice();
        String actedBy = a.getActedBy() == null ? null
                : names.computeIfAbsent(a.getActedBy(), id -> users.findById(id).map(AppUser::getFullName).orElse(null));
        return new AlertResponse(a.getId(), a.getType(), a.getStatus(), a.getStatus().isOpen(), a.getTitle(), a.getMessage(),
                r == null ? null : r.getId(), r == null ? null : r.getFullName(), r == null ? null : r.getEmail(),
                r == null ? null : r.getPhone(),
                l == null ? null : l.getId(), l == null ? null : space(l.getUnit()),
                l == null ? null : l.getUnit().getBuilding().getName(),
                inv == null ? null : inv.getId(), inv == null ? null : inv.getInvoiceNumber(),
                a.getDueDate(), a.getDueDate() == null ? null : ChronoUnit.DAYS.between(LocalDate.now(), a.getDueDate()),
                a.getAmount(), currency, a.getCreatedAt(), a.getReadAt(), a.getActedAt(), actedBy, a.getEmailedTo());
    }

    static String space(Unit u) {
        return u.getKind() == UnitKind.WHOLE_FLOOR ? u.getFloor().getName() + " (whole floor)" : "Unit " + u.getUnitNumber();
    }

    // ---------- Actions: email the renter, or leave it ----------

    public record EmailDraft(String to, String subject, String body, boolean emailEnabled) {}

    public record SendEmailRequest(@Size(max = 200) String to, @NotBlank @Size(max = 300) String subject,
                                   @NotBlank @Size(max = 20000) String body) {}

    /** The email the owner can send for this alert, filled in from the organization's templates. */
    @Transactional(readOnly = true)
    public EmailDraft draft(UUID orgId, UUID id) {
        OwnerAlert a = find(id);
        OrgSettings s = settings.current();
        Map<String, Object> v = values(orgId, a, s);
        String subject, body;
        switch (a.getType()) {
            case RENT_OVERDUE -> { subject = s.getOverdueEmailSubject(); body = s.getOverdueEmailTemplate(); }
            case LEASE_ENDING -> { subject = s.getLeaseEndingEmailSubject(); body = s.getLeaseEndingEmailTemplate(); }
            default -> { subject = s.getReminderEmailSubject(); body = s.getReminderEmailTemplate(); }
        }
        return new EmailDraft(a.getRenter() == null ? null : a.getRenter().getEmail(),
                Templates.render(subject, v), Templates.render(body, v), notifications.channelEnabled(Channel.EMAIL));
    }

    private Map<String, Object> values(UUID orgId, OwnerAlert a, OrgSettings s) {
        Organization org = organizations.findById(orgId).orElseThrow();
        Map<String, Object> v;
        if (a.getInvoice() != null) {
            long late = a.getDueDate() == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(a.getDueDate(), LocalDate.now()));
            v = ReminderService.values(org, s, a.getInvoice(), (int) late);
        } else {
            v = new HashMap<>();
            v.put("renter_name", a.getRenter().getFullName());
            v.put("amount", Templates.money(a.getAmount()));
            v.put("total", Templates.money(a.getAmount()));
            v.put("currency", s.getCurrency());
            v.put("due_date", Templates.date(a.getDueDate()));
            v.put("invoice_number", "-");
            v.put("days_overdue", "0 days");
            v.put("organization", org.getName());
            v.put("organization_phone", org.getPhone() == null ? "" : org.getPhone());
            v.put("period", "-");
        }
        Lease l = a.getLease();
        if (l != null) {
            v.put("unit", space(l.getUnit()));
            v.put("building", l.getUnit().getBuilding().getName());
            v.put("end_date", Templates.date(l.getEndDate()));
            long left = ChronoUnit.DAYS.between(LocalDate.now(), l.getEndDate());
            v.put("days_left", left == 1 ? "1 day" : left + " days");
        }
        return v;
    }

    /** Emails the renter (the owner may edit the text first) and marks the alert as done. */
    @Transactional
    public AlertResponse sendEmail(UUID orgId, UUID userId, UUID id, SendEmailRequest r) {
        OwnerAlert a = find(id);
        if (!notifications.channelEnabled(Channel.EMAIL)) {
            throw ApiException.badRequest("EMAIL_OFF", "Email is turned off. The system owner can turn it on under System settings → Email.");
        }
        String to = r.to() != null && !r.to().isBlank() ? r.to().trim() : a.getRenter() == null ? null : a.getRenter().getEmail();
        if (to == null || to.isBlank()) {
            throw ApiException.badRequest("NO_EMAIL", "This renter has no email address. Add one on the renter's page, or type an address.");
        }
        if (!to.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) throw ApiException.badRequest("INVALID_EMAIL", "That email address is not valid");
        String kind = switch (a.getType()) {
            case RENT_DUE -> "RENT_REMINDER";
            case RENT_OVERDUE -> "RENT_OVERDUE";
            case LEASE_ENDING -> "LEASE_ENDING";
        };
        UUID ref = a.getInvoice() != null ? a.getInvoice().getId() : a.getLease() != null ? a.getLease().getId() : a.getId();
        Notification n = notifications.send(new NotificationService.Message(orgId, Channel.EMAIL, to, r.subject().trim(),
                r.body(), kind, ref, null));
        if (n == null) throw ApiException.badRequest("NOT_SENT", "The email could not be sent");
        if (n.getStatus() == Notification.DeliveryStatus.FAILED) {
            throw ApiException.badRequest("EMAIL_FAILED", "The email could not be sent: " + n.getError());
        }
        a.setStatus(Status.EMAILED);
        a.setEmailedTo(to);
        a.setActedAt(Instant.now());
        a.setActedBy(userId);
        if (a.getReadAt() == null) a.setReadAt(Instant.now());
        return get(id);
    }

    /** "Leave": the owner saw it and will not email; the alert moves to Done. */
    @Transactional
    public AlertResponse dismiss(UUID userId, UUID id) {
        OwnerAlert a = find(id);
        if (a.getStatus().isOpen()) {
            a.setStatus(Status.DISMISSED);
            a.setActedAt(Instant.now());
            a.setActedBy(userId);
            if (a.getReadAt() == null) a.setReadAt(Instant.now());
        }
        return get(id);
    }

    /** Puts a done alert back in the open list. */
    @Transactional
    public AlertResponse reopen(UUID id) {
        OwnerAlert a = find(id);
        if (a.getStatus() == Status.EMAILED || a.getStatus() == Status.DISMISSED) {
            a.setStatus(Status.READ);
            a.setActedAt(null);
            a.setActedBy(null);
        }
        return get(id);
    }

    @Transactional
    public AlertResponse markRead(UUID id) {
        OwnerAlert a = find(id);
        if (a.getStatus() == Status.NEW) {
            a.setStatus(Status.READ);
            a.setReadAt(Instant.now());
        }
        return get(id);
    }

    @Transactional
    public int markAllRead() {
        int n = 0;
        for (OwnerAlert a : alerts.findByStatusIn(EnumSet.of(Status.NEW))) {
            a.setStatus(Status.READ);
            a.setReadAt(Instant.now());
            n++;
        }
        return n;
    }

    // ---------- Optional daily email to the owner ----------

    /** When turned on, emails the owner a short list of the alerts created today. */
    @Transactional
    public int emailOwnerDigest(UUID orgId, List<OwnerAlert> created) {
        OrgSettings s = settings.current();
        if (!s.isEmailOwnerAlerts() || created.isEmpty()) return 0;
        Organization org = organizations.findById(orgId).orElseThrow();
        AppUser owner = users.findFirstByOrgIdAndRoleOrderByCreatedAtAsc(orgId, Role.OWNER).orElse(null);
        String to = owner != null && owner.getEmail() != null ? owner.getEmail() : org.getEmail();
        if (to == null || to.isBlank()) return 0;
        StringBuilder b = new StringBuilder("Dear ").append(owner == null ? org.getName() : owner.getFullName())
                .append(",\n\nThere ").append(created.size() == 1 ? "is 1 new alert" : "are " + created.size() + " new alerts")
                .append(" for ").append(org.getName()).append(":\n\n");
        for (OwnerAlert a : created) b.append("- ").append(a.getTitle()).append(": ").append(a.getMessage()).append("\n");
        b.append("\nSign in and open the bell at the top of the page to email the renter or leave it.\n");
        var n = notifications.send(new NotificationService.Message(orgId, Channel.EMAIL, to,
                created.size() + " new alert" + (created.size() == 1 ? "" : "s") + " for " + org.getName(), b.toString(),
                "OWNER_ALERTS", orgId, "owner-alerts:" + orgId + ":" + LocalDate.now()));
        return n == null ? 0 : 1;
    }
}
