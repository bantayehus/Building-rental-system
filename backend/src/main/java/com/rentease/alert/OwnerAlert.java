package com.rentease.alert;

import com.rentease.billing.Invoice;
import com.rentease.common.TenantEntity;
import com.rentease.lease.Lease;
import com.rentease.renter.Renter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Something the building owner or office staff should act on, shown under the bell in the app:
 * rent due soon, rent overdue, or a lease about to end. From the alert they email the renter or leave it.
 */
@Entity
@Table(name = "owner_alert")
public class OwnerAlert extends TenantEntity {

    public enum Type { RENT_DUE, RENT_OVERDUE, LEASE_ENDING }

    /** NEW and READ are open (waiting for the owner); the rest are done. */
    public enum Status {
        NEW, READ, EMAILED, DISMISSED, RESOLVED;
        public boolean isOpen() { return this == NEW || this == READ; }
    }

    @Enumerated(EnumType.STRING) @Column(nullable = false) private Type type;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Status status = Status.NEW;
    @Column(nullable = false) private String title;
    @Column(nullable = false) private String message;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "renter_id") private Renter renter;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "lease_id") private Lease lease;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "invoice_id") private Invoice invoice;
    @Column(name = "due_date") private LocalDate dueDate;
    private BigDecimal amount;
    @Column(name = "dedupe_key", nullable = false) private String dedupeKey;
    @Column(name = "read_at") private Instant readAt;
    @Column(name = "acted_at") private Instant actedAt;
    @Column(name = "acted_by") private UUID actedBy;
    @Column(name = "emailed_to") private String emailedTo;

    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public Renter getRenter() { return renter; }
    public void setRenter(Renter renter) { this.renter = renter; }
    public Lease getLease() { return lease; }
    public void setLease(Lease lease) { this.lease = lease; }
    public Invoice getInvoice() { return invoice; }
    public void setInvoice(Invoice invoice) { this.invoice = invoice; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getDedupeKey() { return dedupeKey; }
    public void setDedupeKey(String dedupeKey) { this.dedupeKey = dedupeKey; }
    public Instant getReadAt() { return readAt; }
    public void setReadAt(Instant readAt) { this.readAt = readAt; }
    public Instant getActedAt() { return actedAt; }
    public void setActedAt(Instant actedAt) { this.actedAt = actedAt; }
    public UUID getActedBy() { return actedBy; }
    public void setActedBy(UUID actedBy) { this.actedBy = actedBy; }
    public String getEmailedTo() { return emailedTo; }
    public void setEmailedTo(String emailedTo) { this.emailedTo = emailedTo; }
}
