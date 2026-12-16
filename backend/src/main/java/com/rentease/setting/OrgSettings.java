package com.rentease.setting;

import com.rentease.common.TenantEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.UUID;

/** Per-organization configuration: money, numbering, late fees, automation and branding. */
@Entity
@Table(name = "org_settings")
public class OrgSettings extends TenantEntity {
    @Column(nullable = false) private String currency = "ETB";
    @Column(name = "tax_rate", nullable = false) private BigDecimal taxRate = BigDecimal.ZERO;
    @Column(name = "invoice_prefix", nullable = false) private String invoicePrefix = "INV";
    @Column(name = "next_invoice_number", nullable = false) private long nextInvoiceNumber = 1;
    @Column(name = "receipt_prefix", nullable = false) private String receiptPrefix = "RCT";
    @Column(name = "next_receipt_number", nullable = false) private long nextReceiptNumber = 1;
    @Column(name = "payment_due_days", nullable = false) private int paymentDueDays = 5;
    @Column(name = "grace_days", nullable = false) private int graceDays = 0;
    @Enumerated(EnumType.STRING)
    @Column(name = "late_fee_type", nullable = false) private LateFeeType lateFeeType = LateFeeType.NONE;
    @Column(name = "late_fee_value", nullable = false) private BigDecimal lateFeeValue = BigDecimal.ZERO;
    @Column(name = "auto_generate_invoices", nullable = false) private boolean autoGenerateInvoices = true;
    @Column(name = "lease_expiry_alert_days", nullable = false) private int leaseExpiryAlertDays = 30;
    @Column(name = "primary_color", nullable = false) private String primaryColor = "#2563eb";
    @Column(name = "logo_file_id") private UUID logoFileId;
    @Column(name = "invoice_footer") private String invoiceFooter;

    public String nextInvoiceNumber() {
        return String.format("%s-%05d", invoicePrefix, nextInvoiceNumber++);
    }

    public String nextReceiptNumber() {
        return String.format("%s-%05d", receiptPrefix, nextReceiptNumber++);
    }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getTaxRate() { return taxRate; }
    public void setTaxRate(BigDecimal taxRate) { this.taxRate = taxRate; }
    public String getInvoicePrefix() { return invoicePrefix; }
    public void setInvoicePrefix(String invoicePrefix) { this.invoicePrefix = invoicePrefix; }
    public long getNextInvoiceNumber() { return nextInvoiceNumber; }
    public String getReceiptPrefix() { return receiptPrefix; }
    public void setReceiptPrefix(String receiptPrefix) { this.receiptPrefix = receiptPrefix; }
    public int getPaymentDueDays() { return paymentDueDays; }
    public void setPaymentDueDays(int paymentDueDays) { this.paymentDueDays = paymentDueDays; }
    public int getGraceDays() { return graceDays; }
    public void setGraceDays(int graceDays) { this.graceDays = graceDays; }
    public LateFeeType getLateFeeType() { return lateFeeType; }
    public void setLateFeeType(LateFeeType lateFeeType) { this.lateFeeType = lateFeeType; }
    public BigDecimal getLateFeeValue() { return lateFeeValue; }
    public void setLateFeeValue(BigDecimal lateFeeValue) { this.lateFeeValue = lateFeeValue; }
    public boolean isAutoGenerateInvoices() { return autoGenerateInvoices; }
    public void setAutoGenerateInvoices(boolean autoGenerateInvoices) { this.autoGenerateInvoices = autoGenerateInvoices; }
    public int getLeaseExpiryAlertDays() { return leaseExpiryAlertDays; }
    public void setLeaseExpiryAlertDays(int leaseExpiryAlertDays) { this.leaseExpiryAlertDays = leaseExpiryAlertDays; }
    public String getPrimaryColor() { return primaryColor; }
    public void setPrimaryColor(String primaryColor) { this.primaryColor = primaryColor; }
    public UUID getLogoFileId() { return logoFileId; }
    public void setLogoFileId(UUID logoFileId) { this.logoFileId = logoFileId; }
    public String getInvoiceFooter() { return invoiceFooter; }
    public void setInvoiceFooter(String invoiceFooter) { this.invoiceFooter = invoiceFooter; }
}
