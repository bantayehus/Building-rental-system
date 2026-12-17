package com.rentease.notification;

import com.rentease.notification.Notification.Channel;
import com.rentease.notification.Notification.DeliveryStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Sends one email or SMS, records it, and never sends the same reminder twice (dedupe key). */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository repo;
    private final EmailSender email;
    private final SmsSender sms;

    public NotificationService(NotificationRepository repo, EmailSender email, SmsSender sms) {
        this.repo = repo;
        this.email = email;
        this.sms = sms;
    }

    public record Message(UUID orgId, Channel channel, String recipient, String subject, String body, String kind,
                          UUID refId, String dedupeKey) {}

    public boolean channelEnabled(Channel channel) {
        return channel == Channel.EMAIL ? email.enabled() : sms.enabled();
    }

    /**
     * Sends the message if its channel is turned on and it was not sent before.
     * Returns the record, or null when nothing was sent (channel off, no recipient, or already sent).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Notification send(Message m) {
        if (m.recipient() == null || m.recipient().isBlank()) return null;
        if (!channelEnabled(m.channel())) return null;
        if (m.dedupeKey() != null && repo.existsByDedupeKey(m.dedupeKey())) return null;
        Notification n = new Notification();
        n.setOrgId(m.orgId());
        n.setChannel(m.channel());
        n.setRecipient(m.recipient().trim());
        n.setSubject(m.subject());
        n.setBody(m.body());
        n.setKind(m.kind());
        n.setRefId(m.refId());
        n.setDedupeKey(m.dedupeKey());
        try {
            if (m.channel() == Channel.EMAIL) {
                email.send(n.getRecipient(), m.subject(), m.body());
                n.setStatus(DeliveryStatus.SENT);
            } else {
                n.setStatus(sms.send(n.getRecipient(), m.body()) == SmsSender.Result.SENT ? DeliveryStatus.SENT : DeliveryStatus.LOGGED);
            }
            n.setSentAt(Instant.now());
        } catch (Exception e) {
            log.warn("Sending {} to {} failed: {}", m.channel(), n.getRecipient(), e.getMessage());
            n.setStatus(DeliveryStatus.FAILED);
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            n.setError(msg.length() > 990 ? msg.substring(0, 990) : msg);
            // A failed attempt keeps no dedupe key, so the next run tries again.
            n.setDedupeKey(null);
        }
        return repo.save(n);
    }
}
