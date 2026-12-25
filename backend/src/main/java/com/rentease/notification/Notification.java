package com.rentease.notification;

import com.rentease.common.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/** Every email the system sends (or tried to send). {@code orgId} is null for platform messages. */
@Entity
@Table(name = "notification")
public class Notification extends BaseEntity {
    @Column(name = "org_id") private UUID orgId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private Channel channel;
    @Column(nullable = false) private String recipient;
    private String subject;
    @Column(nullable = false) private String body;
    @Column(nullable = false) private String kind;
    @Column(name = "ref_id") private UUID refId;
    @Column(name = "dedupe_key") private String dedupeKey;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private DeliveryStatus status;
    private String error;
    @Column(name = "sent_at") private Instant sentAt;

    /** SMS is kept only so messages recorded before SMS was removed can still be read. */
    public enum Channel { EMAIL, SMS }

    /** SENT = delivered to the mail server / SMS gateway; LOGGED = recorded only (older SMS records); FAILED = error. */
    public enum DeliveryStatus { SENT, LOGGED, FAILED }

    public UUID getOrgId() { return orgId; }
    public void setOrgId(UUID orgId) { this.orgId = orgId; }
    public Channel getChannel() { return channel; }
    public void setChannel(Channel channel) { this.channel = channel; }
    public String getRecipient() { return recipient; }
    public void setRecipient(String recipient) { this.recipient = recipient; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public UUID getRefId() { return refId; }
    public void setRefId(UUID refId) { this.refId = refId; }
    public String getDedupeKey() { return dedupeKey; }
    public void setDedupeKey(String dedupeKey) { this.dedupeKey = dedupeKey; }
    public DeliveryStatus getStatus() { return status; }
    public void setStatus(DeliveryStatus status) { this.status = status; }
    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
}
