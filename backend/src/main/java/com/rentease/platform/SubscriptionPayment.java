package com.rentease.platform;

import com.rentease.common.BaseEntity;
import com.rentease.file.StoredFile;
import com.rentease.organization.Organization;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A subscription fee an organization paid to the system owner, waiting for (or after) review. */
@Entity
@Table(name = "subscription_payment")
public class SubscriptionPayment extends BaseEntity {

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "org_id")
    private Organization organization;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "plan_id")
    private SubscriptionPlan plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private SubscriptionPaymentKind kind = SubscriptionPaymentKind.SUBSCRIPTION;
    /** For EXTRA_BUILDINGS payments: how many buildings are added. */
    @Column(name = "extra_buildings", nullable = false) private int extraBuildings;
    /** True when the system owner recorded the payment directly (e.g. cash at the office). */
    @Column(name = "recorded_by_admin", nullable = false) private boolean recordedByAdmin;
    @Column(nullable = false) private int months;
    @Column(nullable = false) private BigDecimal amount;
    @Column(nullable = false) private String currency;
    @Column(name = "transaction_id", nullable = false, unique = true) private String transactionId;
    @Column(name = "payment_method", nullable = false) private String paymentMethod;
    @Column(name = "payer_name") private String payerName;
    @Column(name = "payment_date") private LocalDate paymentDate;
    private String note;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "receipt_file_id")
    private StoredFile receiptFile;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubscriptionPaymentStatus status = SubscriptionPaymentStatus.PENDING;

    @Column(name = "review_note") private String reviewNote;
    @Column(name = "reviewed_by") private UUID reviewedBy;
    @Column(name = "reviewed_at") private Instant reviewedAt;
    @Column(name = "period_start") private Instant periodStart;
    @Column(name = "period_end") private Instant periodEnd;

    public Organization getOrganization() { return organization; }
    public void setOrganization(Organization organization) { this.organization = organization; }
    public SubscriptionPlan getPlan() { return plan; }
    public void setPlan(SubscriptionPlan plan) { this.plan = plan; }
    public SubscriptionPaymentKind getKind() { return kind; }
    public void setKind(SubscriptionPaymentKind kind) { this.kind = kind; }
    public int getExtraBuildings() { return extraBuildings; }
    public void setExtraBuildings(int extraBuildings) { this.extraBuildings = extraBuildings; }
    public boolean isRecordedByAdmin() { return recordedByAdmin; }
    public void setRecordedByAdmin(boolean recordedByAdmin) { this.recordedByAdmin = recordedByAdmin; }
    public int getMonths() { return months; }
    public void setMonths(int months) { this.months = months; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
    public String getPayerName() { return payerName; }
    public void setPayerName(String payerName) { this.payerName = payerName; }
    public LocalDate getPaymentDate() { return paymentDate; }
    public void setPaymentDate(LocalDate paymentDate) { this.paymentDate = paymentDate; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public StoredFile getReceiptFile() { return receiptFile; }
    public void setReceiptFile(StoredFile receiptFile) { this.receiptFile = receiptFile; }
    public SubscriptionPaymentStatus getStatus() { return status; }
    public void setStatus(SubscriptionPaymentStatus status) { this.status = status; }
    public String getReviewNote() { return reviewNote; }
    public void setReviewNote(String reviewNote) { this.reviewNote = reviewNote; }
    public UUID getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(UUID reviewedBy) { this.reviewedBy = reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public Instant getPeriodStart() { return periodStart; }
    public void setPeriodStart(Instant periodStart) { this.periodStart = periodStart; }
    public Instant getPeriodEnd() { return periodEnd; }
    public void setPeriodEnd(Instant periodEnd) { this.periodEnd = periodEnd; }
}
