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
            @NotBlank @Pattern(regexp = "#[0-9a-fA-F]{6}", message = "must be a hex colour like #2563eb") String primaryColor,
            UUID logoFileId,
            @Size(max = 1000) String invoiceFooter) {}

    public record SettingsResponse(String currency, BigDecimal taxRate, String invoicePrefix, long nextInvoiceNumber,
                                   String receiptPrefix, int paymentDueDays, int graceDays, LateFeeType lateFeeType,
                                   BigDecimal lateFeeValue, boolean autoGenerateInvoices, int leaseExpiryAlertDays,
                                   String primaryColor, UUID logoFileId, String invoiceFooter) {
        public static SettingsResponse from(OrgSettings s) {
            return new SettingsResponse(s.getCurrency(), s.getTaxRate(), s.getInvoicePrefix(), s.getNextInvoiceNumber(),
                    s.getReceiptPrefix(), s.getPaymentDueDays(), s.getGraceDays(), s.getLateFeeType(), s.getLateFeeValue(),
                    s.isAutoGenerateInvoices(), s.getLeaseExpiryAlertDays(), s.getPrimaryColor(), s.getLogoFileId(),
                    s.getInvoiceFooter());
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
        s.setPrimaryColor(r.primaryColor());
        s.setLogoFileId(r.logoFileId());
        s.setInvoiceFooter(r.invoiceFooter());
        return s;
    }
}
