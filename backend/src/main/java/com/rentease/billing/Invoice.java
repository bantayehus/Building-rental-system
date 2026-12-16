package com.rentease.billing;

import com.rentease.common.TenantEntity;
import com.rentease.lease.Lease;
import com.rentease.renter.Renter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "invoice")
public class Invoice extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lease_id")
    private Lease lease;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "renter_id")
    private Renter renter;
    @Column(name = "invoice_number", nullable = false) private String invoiceNumber;
    @Column(name = "period_start") private LocalDate periodStart;
    @Column(name = "period_end") private LocalDate periodEnd;
    @Column(name = "issue_date", nullable = false) private LocalDate issueDate;
    @Column(name = "due_date", nullable = false) private LocalDate dueDate;
    @Column(nullable = false) private BigDecimal subtotal = BigDecimal.ZERO;
    @Column(name = "tax_amount", nullable = false) private BigDecimal taxAmount = BigDecimal.ZERO;
    @Column(name = "late_fee", nullable = false) private BigDecimal lateFee = BigDecimal.ZERO;
    @Column(nullable = false) private BigDecimal total = BigDecimal.ZERO;
    @Column(name = "paid_amount", nullable = false) private BigDecimal paidAmount = BigDecimal.ZERO;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private InvoiceStatus status = InvoiceStatus.ISSUED;
    private String notes;

    @ElementCollection
    @CollectionTable(name = "invoice_item", joinColumns = @JoinColumn(name = "invoice_id"))
    @OrderColumn(name = "line_no")
    private List<InvoiceItem> items = new ArrayList<>();

    public BigDecimal balance() {
        return status == InvoiceStatus.VOID ? BigDecimal.ZERO : total.subtract(paidAmount);
    }

    /** Recomputes the status from the amounts paid, keeping OVERDUE while money is owed.
     *  The daily job re-marks unpaid invoices that are past due as OVERDUE. */
    public void refreshStatus() {
        if (status == InvoiceStatus.VOID) return;
        if (paidAmount.compareTo(total) >= 0) status = InvoiceStatus.PAID;
        else if (status == InvoiceStatus.OVERDUE) status = InvoiceStatus.OVERDUE;
        else status = paidAmount.signum() > 0 ? InvoiceStatus.PARTIALLY_PAID : InvoiceStatus.ISSUED;
    }

    public Lease getLease() { return lease; }
    public void setLease(Lease lease) { this.lease = lease; }
    public Renter getRenter() { return renter; }
    public void setRenter(Renter renter) { this.renter = renter; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public void setInvoiceNumber(String invoiceNumber) { this.invoiceNumber = invoiceNumber; }
    public LocalDate getPeriodStart() { return periodStart; }
    public void setPeriodStart(LocalDate periodStart) { this.periodStart = periodStart; }
    public LocalDate getPeriodEnd() { return periodEnd; }
    public void setPeriodEnd(LocalDate periodEnd) { this.periodEnd = periodEnd; }
    public LocalDate getIssueDate() { return issueDate; }
    public void setIssueDate(LocalDate issueDate) { this.issueDate = issueDate; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal taxAmount) { this.taxAmount = taxAmount; }
    public BigDecimal getLateFee() { return lateFee; }
    public void setLateFee(BigDecimal lateFee) { this.lateFee = lateFee; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public BigDecimal getPaidAmount() { return paidAmount; }
    public void setPaidAmount(BigDecimal paidAmount) { this.paidAmount = paidAmount; }
    public InvoiceStatus getStatus() { return status; }
    public void setStatus(InvoiceStatus status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public List<InvoiceItem> getItems() { return items; }
}
