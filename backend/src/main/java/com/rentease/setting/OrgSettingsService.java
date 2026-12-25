package com.rentease.setting;

import com.rentease.common.ApiException;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class OrgSettingsService {

    private final OrgSettingsRepository repo;

    public OrgSettingsService(OrgSettingsRepository repo) {
        this.repo = repo;
    }

    /** Returns the organization's settings row, creating defaults the first time. */
    @Transactional
    public OrgSettings current() {
        return repo.findFirstBy().orElseGet(() -> repo.save(new OrgSettings()));
    }

    public record SettingsRequest(
            @NotBlank @Size(max = 10) String currency,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal taxRate,
            @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9-]+", message = "letters, digits and dashes only") String invoicePrefix,
            @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9-]+", message = "letters, digits and dashes only") String receiptPrefix,
            @NotNull @Min(0) @Max(90) Integer paymentDueDays,
            @NotNull @Min(0) @Max(90) Integer graceDays,
            @NotNull LateFeeType lateFeeType,
            @NotNull @DecimalMin("0") BigDecimal lateFeeValue,
            @NotNull Boolean autoGenerateInvoices,
            @NotNull @Min(1) @Max(365) Integer leaseExpiryAlertDays,
            UUID logoFileId,
            @Size(max = 1000) String invoiceFooter,
            @Min(0) @Max(60) Integer invoiceLeadDays,
            Boolean remindersEnabled,
            @Size(max = 50) @Pattern(regexp = "^$|^\\s*\\d{1,3}(\\s*,\\s*\\d{1,3})*\\s*$", message = "numbers separated by commas, e.g. 3,1") String reminderDaysBefore,
            @Size(max = 50) @Pattern(regexp = "^$|^\\s*\\d{1,3}(\\s*,\\s*\\d{1,3})*\\s*$", message = "numbers separated by commas, e.g. 1,7") String overdueReminderDays,
            @Size(max = 200) String reminderEmailSubject,
            @Size(max = 10000) String reminderEmailTemplate,
            @Size(max = 200) String overdueEmailSubject,
            @Size(max = 10000) String overdueEmailTemplate,
            @Size(max = 50000) String leaseAgreementTemplate,
            @Size(max = 20) @Pattern(regexp = "^$|[A-Za-z0-9-]+", message = "letters, digits and dashes only") String agreementPrefix,
            @Min(1) @Max(120) Integer defaultLeaseMonths,
            @Min(1) @Max(60) Integer defaultInitialMonths,
            Boolean alertsEnabled,
            @Min(1) @Max(60) Integer alertDaysBefore,
            Boolean alertOverdue,
            Boolean alertLeaseEnding,
            Boolean emailOwnerAlerts,
            @Size(max = 200) String leaseEndingEmailSubject,
            @Size(max = 10000) String leaseEndingEmailTemplate) {}

    public record SettingsResponse(String currency, BigDecimal taxRate, String invoicePrefix, long nextInvoiceNumber,
                                   String receiptPrefix, int paymentDueDays, int graceDays, LateFeeType lateFeeType,
                                   BigDecimal lateFeeValue, boolean autoGenerateInvoices, int leaseExpiryAlertDays,
                                   UUID logoFileId, String invoiceFooter, int invoiceLeadDays,
                                   boolean remindersEnabled, String reminderDaysBefore, String overdueReminderDays,
                                   String reminderEmailSubject, String reminderEmailTemplate,
                                   String overdueEmailSubject, String overdueEmailTemplate, String leaseAgreementTemplate,
                                   String agreementPrefix, long nextAgreementNumber, int defaultLeaseMonths,
                                   int defaultInitialMonths, boolean alertsEnabled, int alertDaysBefore,
                                   boolean alertOverdue, boolean alertLeaseEnding, boolean emailOwnerAlerts,
                                   String leaseEndingEmailSubject, String leaseEndingEmailTemplate) {
        public static SettingsResponse from(OrgSettings s) {
            return new SettingsResponse(s.getCurrency(), s.getTaxRate(), s.getInvoicePrefix(), s.getNextInvoiceNumber(),
                    s.getReceiptPrefix(), s.getPaymentDueDays(), s.getGraceDays(), s.getLateFeeType(), s.getLateFeeValue(),
                    s.isAutoGenerateInvoices(), s.getLeaseExpiryAlertDays(), s.getLogoFileId(), s.getInvoiceFooter(),
                    s.getInvoiceLeadDays(), s.isRemindersEnabled(), s.getReminderDaysBefore(), s.getOverdueReminderDays(),
                    s.getReminderEmailSubject(),
                    s.getReminderEmailTemplate(), s.getOverdueEmailSubject(),
                    s.getOverdueEmailTemplate(), s.getLeaseAgreementTemplate(), s.getAgreementPrefix(),
                    s.getNextAgreementNumber(), s.getDefaultLeaseMonths(), s.getDefaultInitialMonths(),
                    s.isAlertsEnabled(), s.getAlertDaysBefore(), s.isAlertOverdue(), s.isAlertLeaseEnding(),
                    s.isEmailOwnerAlerts(), s.getLeaseEndingEmailSubject(), s.getLeaseEndingEmailTemplate());
        }
    }

    @Transactional
    public OrgSettings update(SettingsRequest r) {
        if (r.lateFeeType() == LateFeeType.PERCENT && r.lateFeeValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw ApiException.badRequest("INVALID_LATE_FEE", "A percentage late fee cannot be more than 100");
        }
        OrgSettings s = current();
        s.setCurrency(r.currency().trim().toUpperCase());
        s.setTaxRate(r.taxRate());
        s.setInvoicePrefix(r.invoicePrefix().trim().toUpperCase());
        s.setReceiptPrefix(r.receiptPrefix().trim().toUpperCase());
        s.setPaymentDueDays(r.paymentDueDays());
        s.setGraceDays(r.graceDays());
        s.setLateFeeType(r.lateFeeType());
        s.setLateFeeValue(r.lateFeeValue());
        s.setAutoGenerateInvoices(r.autoGenerateInvoices());
        s.setLeaseExpiryAlertDays(r.leaseExpiryAlertDays());
        s.setLogoFileId(r.logoFileId());
        s.setInvoiceFooter(r.invoiceFooter());
        // The fields below are optional so older clients keep working; null keeps the current value.
        if (r.invoiceLeadDays() != null) s.setInvoiceLeadDays(r.invoiceLeadDays());
        if (r.remindersEnabled() != null) s.setRemindersEnabled(r.remindersEnabled());
        if (r.reminderDaysBefore() != null) s.setReminderDaysBefore(clean(r.reminderDaysBefore()));
        if (r.overdueReminderDays() != null) s.setOverdueReminderDays(clean(r.overdueReminderDays()));
        if (r.reminderEmailSubject() != null) s.setReminderEmailSubject(blankToNull(r.reminderEmailSubject()));
        if (r.reminderEmailTemplate() != null) s.setReminderEmailTemplate(blankToNull(r.reminderEmailTemplate()));
        if (r.overdueEmailSubject() != null) s.setOverdueEmailSubject(blankToNull(r.overdueEmailSubject()));
        if (r.overdueEmailTemplate() != null) s.setOverdueEmailTemplate(blankToNull(r.overdueEmailTemplate()));
        if (r.leaseAgreementTemplate() != null) s.setLeaseAgreementTemplate(blankToNull(r.leaseAgreementTemplate()));
        if (r.agreementPrefix() != null && !r.agreementPrefix().isBlank()) s.setAgreementPrefix(r.agreementPrefix().trim().toUpperCase());
        if (r.defaultLeaseMonths() != null) s.setDefaultLeaseMonths(r.defaultLeaseMonths());
        if (r.defaultInitialMonths() != null) s.setDefaultInitialMonths(r.defaultInitialMonths());
        if (r.alertsEnabled() != null) s.setAlertsEnabled(r.alertsEnabled());
        if (r.alertDaysBefore() != null) s.setAlertDaysBefore(r.alertDaysBefore());
        if (r.alertOverdue() != null) s.setAlertOverdue(r.alertOverdue());
        if (r.alertLeaseEnding() != null) s.setAlertLeaseEnding(r.alertLeaseEnding());
        if (r.emailOwnerAlerts() != null) s.setEmailOwnerAlerts(r.emailOwnerAlerts());
        if (r.leaseEndingEmailSubject() != null) s.setLeaseEndingEmailSubject(blankToNull(r.leaseEndingEmailSubject()));
        if (r.leaseEndingEmailTemplate() != null) s.setLeaseEndingEmailTemplate(blankToNull(r.leaseEndingEmailTemplate()));
        return s;
    }

    /** "3, 1 ,7" becomes "7,3,1": distinct day numbers, largest first. */
    static String clean(String days) {
        return com.rentease.setting.PlatformSettingsService.parseInts(days).stream().distinct()
                .sorted(java.util.Comparator.reverseOrder()).map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(","));
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v;
    }

    /** Text the owner sees as the default when a template is left empty. */
    public static java.util.Map<String, String> defaults() {
        return java.util.Map.of(
                "reminderEmailSubject", OrgTemplates.REMINDER_EMAIL_SUBJECT,
                "reminderEmailTemplate", OrgTemplates.REMINDER_EMAIL,
                "overdueEmailSubject", OrgTemplates.OVERDUE_EMAIL_SUBJECT,
                "overdueEmailTemplate", OrgTemplates.OVERDUE_EMAIL,
                "leaseEndingEmailSubject", OrgTemplates.LEASE_ENDING_EMAIL_SUBJECT,
                "leaseEndingEmailTemplate", OrgTemplates.LEASE_ENDING_EMAIL,
                "leaseAgreementTemplate", OrgTemplates.LEASE_AGREEMENT);
    }
}
