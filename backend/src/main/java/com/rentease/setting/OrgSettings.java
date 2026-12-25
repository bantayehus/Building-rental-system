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
    @Column(name = "invoice_lead_days", nullable = false) private int invoiceLeadDays = 7;
    @Column(name = "reminders_enabled", nullable = false) private boolean remindersEnabled = false;
    @Column(name = "reminder_days_before", nullable = false) private String reminderDaysBefore = "3,1";
    @Column(name = "overdue_reminder_days", nullable = false) private String overdueReminderDays = "1,7";
    @Column(name = "reminder_email_subject") private String reminderEmailSubject;
    @Column(name = "reminder_email_template") private String reminderEmailTemplate;
    @Column(name = "overdue_email_subject") private String overdueEmailSubject;
    @Column(name = "overdue_email_template") private String overdueEmailTemplate;
    @Column(name = "lease_agreement_template") private String leaseAgreementTemplate;
    @Column(name = "alerts_enabled", nullable = false) private boolean alertsEnabled = true;
    @Column(name = "alert_days_before", nullable = false) private int alertDaysBefore = 5;
    @Column(name = "alert_overdue", nullable = false) private boolean alertOverdue = true;
    @Column(name = "alert_lease_ending", nullable = false) private boolean alertLeaseEnding = true;
    @Column(name = "email_owner_alerts", nullable = false) private boolean emailOwnerAlerts = false;
    @Column(name = "lease_ending_email_subject") private String leaseEndingEmailSubject;
    @Column(name = "lease_ending_email_template") private String leaseEndingEmailTemplate;
    @Column(name = "agreement_prefix", nullable = false) private String agreementPrefix = "AGR";
    @Column(name = "next_agreement_number", nullable = false) private long nextAgreementNumber = 1;
    @Column(name = "default_lease_months", nullable = false) private int defaultLeaseMonths = 12;
    @Column(name = "default_initial_months", nullable = false) private int defaultInitialMonths = 1;
    @Column(name = "logo_file_id") private UUID logoFileId;
    @Column(name = "invoice_footer") private String invoiceFooter;

    public String nextInvoiceNumber() {
        return String.format("%s-%05d", invoicePrefix, nextInvoiceNumber++);
    }

    public String nextAgreementNumber() {
        return String.format("%s-%05d", agreementPrefix, nextAgreementNumber++);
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
    public int getInvoiceLeadDays() { return invoiceLeadDays; }
    public void setInvoiceLeadDays(int v) { this.invoiceLeadDays = v; }
    public boolean isRemindersEnabled() { return remindersEnabled; }
    public void setRemindersEnabled(boolean v) { this.remindersEnabled = v; }
    public String getReminderDaysBefore() { return reminderDaysBefore; }
    public void setReminderDaysBefore(String v) { this.reminderDaysBefore = v; }
    public String getOverdueReminderDays() { return overdueReminderDays; }
    public void setOverdueReminderDays(String v) { this.overdueReminderDays = v; }
    public String getReminderEmailSubject() { return or(reminderEmailSubject, OrgTemplates.REMINDER_EMAIL_SUBJECT); }
    public void setReminderEmailSubject(String v) { this.reminderEmailSubject = v; }
    public String getReminderEmailTemplate() { return or(reminderEmailTemplate, OrgTemplates.REMINDER_EMAIL); }
    public void setReminderEmailTemplate(String v) { this.reminderEmailTemplate = v; }
    public String getOverdueEmailSubject() { return or(overdueEmailSubject, OrgTemplates.OVERDUE_EMAIL_SUBJECT); }
    public void setOverdueEmailSubject(String v) { this.overdueEmailSubject = v; }
    public String getOverdueEmailTemplate() { return or(overdueEmailTemplate, OrgTemplates.OVERDUE_EMAIL); }
    public void setOverdueEmailTemplate(String v) { this.overdueEmailTemplate = v; }
    public String getLeaseAgreementTemplate() { return or(leaseAgreementTemplate, OrgTemplates.LEASE_AGREEMENT); }
    public void setLeaseAgreementTemplate(String v) { this.leaseAgreementTemplate = v; }
    public boolean isAlertsEnabled() { return alertsEnabled; }
    public void setAlertsEnabled(boolean v) { this.alertsEnabled = v; }
    public int getAlertDaysBefore() { return alertDaysBefore; }
    public void setAlertDaysBefore(int v) { this.alertDaysBefore = v; }
    public boolean isAlertOverdue() { return alertOverdue; }
    public void setAlertOverdue(boolean v) { this.alertOverdue = v; }
    public boolean isAlertLeaseEnding() { return alertLeaseEnding; }
    public void setAlertLeaseEnding(boolean v) { this.alertLeaseEnding = v; }
    public boolean isEmailOwnerAlerts() { return emailOwnerAlerts; }
    public void setEmailOwnerAlerts(boolean v) { this.emailOwnerAlerts = v; }
    public String getLeaseEndingEmailSubject() { return or(leaseEndingEmailSubject, OrgTemplates.LEASE_ENDING_EMAIL_SUBJECT); }
    public void setLeaseEndingEmailSubject(String v) { this.leaseEndingEmailSubject = v; }
    public String getLeaseEndingEmailTemplate() { return or(leaseEndingEmailTemplate, OrgTemplates.LEASE_ENDING_EMAIL); }
    public void setLeaseEndingEmailTemplate(String v) { this.leaseEndingEmailTemplate = v; }
    public String getAgreementPrefix() { return agreementPrefix; }
    public void setAgreementPrefix(String v) { this.agreementPrefix = v; }
    public long getNextAgreementNumber() { return nextAgreementNumber; }
    public int getDefaultLeaseMonths() { return defaultLeaseMonths; }
    public void setDefaultLeaseMonths(int v) { this.defaultLeaseMonths = v; }
    public int getDefaultInitialMonths() { return defaultInitialMonths; }
    public void setDefaultInitialMonths(int v) { this.defaultInitialMonths = v; }

    private static String or(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v;
    }
    public UUID getLogoFileId() { return logoFileId; }
    public void setLogoFileId(UUID logoFileId) { this.logoFileId = logoFileId; }
    public String getInvoiceFooter() { return invoiceFooter; }
    public void setInvoiceFooter(String invoiceFooter) { this.invoiceFooter = invoiceFooter; }
}
