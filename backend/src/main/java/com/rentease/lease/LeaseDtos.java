package com.rentease.lease;

import com.rentease.property.UnitKind;
import com.rentease.renter.RenterService.RenterRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class LeaseDtos {
    private LeaseDtos() {}

    /**
     * Create or edit a lease. The rent is whatever was agreed with the renter (the unit's price is only the default).
     * {@code initialMonths} = months paid in advance at signing; later rent follows {@code billingCycleMonths}.
     */
    public record LeaseRequest(@NotNull UUID unitId, @NotNull UUID renterId, @NotNull LocalDate startDate,
                               @NotNull LocalDate endDate, @DecimalMin("0") BigDecimal monthlyRent,
                               @DecimalMin("0") BigDecimal deposit, @NotNull Integer billingCycleMonths,
                               @Min(1) @Max(60) Integer initialMonths, Boolean collectDeposit,
                               LocalDate signedOn, @Size(max = 10000) String terms) {}

    public record TerminateRequest(@NotNull LocalDate terminationDate, @Size(max = 1000) String reason) {}

    public record RenewRequest(@NotNull LocalDate endDate, @DecimalMin("0") BigDecimal monthlyRent) {}

    public record SignRequest(@NotNull LocalDate signedOn) {}

    public record LeaseResponse(UUID id, UUID unitId, String unitNumber, UnitKind unitKind, String floorName,
                                UUID buildingId, String buildingName,
                                UUID renterId, String renterName, String renterPhone, LocalDate startDate,
                                LocalDate endDate, BigDecimal monthlyRent, BigDecimal deposit, int billingCycleMonths,
                                Integer initialMonths, boolean collectDeposit, String agreementNumber, LocalDate signedOn,
                                LeaseStatus status, String terms, LocalDate invoicedUntil, LocalDate terminatedAt,
                                LocalDate nextPaymentDate, Instant createdAt) {
        public static LeaseResponse from(Lease l) {
            var u = l.getUnit();
            LocalDate next = null;
            if (l.getStatus() == LeaseStatus.ACTIVE) {
                LocalDate candidate = l.getInvoicedUntil() == null ? l.getStartDate() : l.getInvoicedUntil().plusDays(1);
                if (!candidate.isAfter(l.getEndDate())) next = candidate;
            }
            return new LeaseResponse(l.getId(), u.getId(), u.getUnitNumber(), u.getKind(), u.getFloor().getName(),
                    u.getBuilding().getId(), u.getBuilding().getName(), l.getRenter().getId(), l.getRenter().getFullName(),
                    l.getRenter().getPhone(), l.getStartDate(), l.getEndDate(), l.getMonthlyRent(), l.getDeposit(),
                    l.getBillingCycleMonths(), l.getInitialMonths(), l.isCollectDeposit(), l.getAgreementNumber(),
                    l.getSignedOn(), l.getStatus(), l.getTerms(), l.getInvoicedUntil(), l.getTerminatedAt(), next,
                    l.getCreatedAt());
        }
    }

    /** The printable lease agreement letter. */
    public record AgreementResponse(UUID leaseId, String agreementNumber, String title, String body, LocalDate signedOn,
                                    String organizationName, String renterName) {}

    // ---------- New rental (one screen: renter + space + price + first payment) ----------

    public record InitialPayment(@NotNull @DecimalMin("0.01") BigDecimal amount, @NotBlank @Size(max = 80) String method,
                                 @Size(max = 150) String reference, LocalDate paidOn) {}

    /**
     * Either {@code renterId} (an existing renter) or {@code renter} (details of a new one).
     * The end date defaults to start + {@code leaseMonths} (or the organization's default lease length).
     */
    public record RentalRequest(UUID renterId, @Valid RenterRequest renter, @NotNull UUID unitId,
                                @NotNull LocalDate startDate, LocalDate endDate, @Min(1) @Max(240) Integer leaseMonths,
                                @NotNull @DecimalMin("0") BigDecimal monthlyRent, @DecimalMin("0") BigDecimal deposit,
                                Boolean collectDeposit, @NotNull @Min(1) @Max(60) Integer initialMonths,
                                @NotNull Integer billingCycleMonths, LocalDate signedOn, @Size(max = 10000) String terms,
                                @Valid InitialPayment payment) {}

    /** What the renter pays at signing and afterwards. */
    public record RentalQuote(BigDecimal monthlyRent, int initialMonths, BigDecimal initialRent, BigDecimal initialTax,
                              BigDecimal deposit, BigDecimal totalAtSigning, LocalDate startDate, LocalDate endDate,
                              LocalDate paidUntil, LocalDate nextPaymentDate, int billingCycleMonths,
                              BigDecimal nextPaymentAmount, BigDecimal taxRate, String currency) {}

    public record InvoiceLine(UUID id, String invoiceNumber, BigDecimal total, BigDecimal balance, LocalDate dueDate) {}

    public record PaymentLine(UUID id, String receiptNumber, BigDecimal amount, String invoiceNumber) {}

    public record RentalResponse(LeaseResponse lease, RentalQuote quote, List<InvoiceLine> invoices,
                                 List<PaymentLine> payments, BigDecimal balanceDue) {}
}
