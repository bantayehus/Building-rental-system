package com.rentease.notification;

import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.notification.Notification.Channel;
import com.rentease.notification.Notification.DeliveryStatus;
import com.rentease.security.CurrentUser;
import com.rentease.user.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class NotificationController {

    private final NotificationRepository repo;
    private final ReminderService reminders;

    public NotificationController(NotificationRepository repo, ReminderService reminders) {
        this.repo = repo;
        this.reminders = reminders;
    }

    public record NotificationResponse(UUID id, UUID orgId, Channel channel, String recipient, String subject, String body,
                                       String kind, UUID refId, DeliveryStatus status, String error, Instant sentAt,
                                       Instant createdAt) {
        static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId(), n.getOrgId(), n.getChannel(), n.getRecipient(), n.getSubject(),
                    n.getBody(), n.getKind(), n.getRefId(), n.getStatus(), n.getError(), n.getSentAt(), n.getCreatedAt());
        }
    }

    /** {@code channel} is accepted for older clients and ignored: only email is sent. */
    public record TestRequest(Channel channel, @NotBlank @jakarta.validation.constraints.Email String to) {}

    /** Messages sent for the organization (owners and staff) or for the whole platform (system owner). */
    @GetMapping("/notifications")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OWNER','MANAGER','ACCOUNTANT')")
    public PageResponse<NotificationResponse> list(@RequestParam(required = false) Channel channel,
                                                   @RequestParam(required = false) DeliveryStatus status,
                                                   @RequestParam(required = false) String q,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        var me = CurrentUser.get();
        boolean all = me.role() == Role.SUPER_ADMIN;
        var p = repo.search(all, all ? null : CurrentUser.orgId(), channel, status, Pages.like(q),
                Pages.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(p, NotificationResponse::from);
    }

    /** Sends the renter a reminder for this invoice now. */
    @PostMapping("/invoices/{id}/remind")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT')")
    public Map<String, Object> remind(@PathVariable UUID id) {
        return Map.of("sent", reminders.remindNow(CurrentUser.orgId(), id));
    }

    /** System owner: send a test email to check the email settings. */
    @PostMapping("/platform/notifications/test")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public NotificationResponse test(@Valid @RequestBody TestRequest r) {
        return NotificationResponse.from(reminders.test(r.to()));
    }
}
