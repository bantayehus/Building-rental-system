package com.rentease.lease;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class LeaseDtos {
    private LeaseDtos() {}

    public record LeaseRequest(@NotNull UUID unitId, @NotNull UUID renterId, @NotNull LocalDate startDate,
                               @NotNull LocalDate endDate, @DecimalMin("0") BigDecimal monthlyRent,
                               @DecimalMin("0") BigDecimal deposit, @NotNull Integer billingCycleMonths,
                               @Size(max = 10000) String terms) {}

    public record TerminateRequest(@NotNull LocalDate terminationDate, @Size(max = 1000) String reason) {}

    public record RenewRequest(@NotNull LocalDate endDate, @DecimalMin("0") BigDecimal monthlyRent) {}

    public record LeaseResponse(UUID id, UUID unitId, String unitNumber, UUID buildingId, String buildingName,
                                UUID renterId, String renterName, String renterPhone, LocalDate startDate,
                                LocalDate endDate, BigDecimal monthlyRent, BigDecimal deposit, int billingCycleMonths,
                                LeaseStatus status, String terms, LocalDate invoicedUntil, LocalDate terminatedAt,
                                Instant createdAt) {
        public static LeaseResponse from(Lease l) {
            var u = l.getUnit();
            return new LeaseResponse(l.getId(), u.getId(), u.getUnitNumber(), u.getBuilding().getId(),
                    u.getBuilding().getName(), l.getRenter().getId(), l.getRenter().getFullName(), l.getRenter().getPhone(),
                    l.getStartDate(), l.getEndDate(), l.getMonthlyRent(), l.getDeposit(), l.getBillingCycleMonths(),
                    l.getStatus(), l.getTerms(), l.getInvoicedUntil(), l.getTerminatedAt(), l.getCreatedAt());
        }
    }
}
