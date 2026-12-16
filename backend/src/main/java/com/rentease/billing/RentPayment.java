package com.rentease.billing;

import com.rentease.common.TenantEntity;
import com.rentease.renter.Renter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Money received from a renter against an invoice. */
@Entity
@Table(name = "rent_payment")
public class RentPayment extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id")
    private Invoice invoice;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "renter_id")
    private Renter renter;
    @Column(name = "receipt_number", nullable = false) private String receiptNumber;
    @Column(nullable = false) private BigDecimal amount;
    @Column(nullable = false) private String method;
    private String reference;
    @Column(name = "paid_on", nullable = false) private LocalDate paidOn;
    private String notes;
    @Column(name = "received_by") private UUID receivedBy;

    public Invoice getInvoice() { return invoice; }
    public void setInvoice(Invoice invoice) { this.invoice = invoice; }
    public Renter getRenter() { return renter; }
    public void setRenter(Renter renter) { this.renter = renter; }
    public String getReceiptNumber() { return receiptNumber; }
    public void setReceiptNumber(String receiptNumber) { this.receiptNumber = receiptNumber; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public LocalDate getPaidOn() { return paidOn; }
    public void setPaidOn(LocalDate paidOn) { this.paidOn = paidOn; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public UUID getReceivedBy() { return receivedBy; }
    public void setReceivedBy(UUID receivedBy) { this.receivedBy = receivedBy; }
}
