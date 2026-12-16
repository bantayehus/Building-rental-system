package com.rentease.platform;

import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SubscriptionDtos {
    private SubscriptionDtos() {}

    public record PlanResponse(UUID id, String name, String description, BigDecimal monthlyPrice, String currency,
                               Integer maxBuildings, Integer maxUnits, Integer maxUsers, String features,
                               boolean active, int sortOrder) {
        public static PlanResponse from(SubscriptionPlan p) {
            return p == null ? null : new PlanResponse(p.getId(), p.getName(), p.getDescription(), p.getMonthlyPrice(),
                    p.getCurrency(), p.getMaxBuildings(), p.getMaxUnits(), p.getMaxUsers(), p.getFeatures(),
                    p.isActive(), p.getSortOrder());
        }
    }

    public record OrganizationSummary(UUID id, String name, String slug, String email, String phone, String address,
                                      OrganizationStatus status, PlanResponse plan, Instant subscriptionEndsAt,
                                      boolean operational, Long daysLeft, Instant createdAt) {
        public static OrganizationSummary from(Organization o) {
            Instant now = Instant.now();
            Long days = o.getSubscriptionEndsAt() == null ? null
                    : Math.max(0, ChronoUnit.DAYS.between(now, o.getSubscriptionEndsAt()));
            return new OrganizationSummary(o.getId(), o.getName(), o.getSlug(), o.getEmail(), o.getPhone(), o.getAddress(),
                    o.getStatus(), PlanResponse.from(o.getPlan()), o.getSubscriptionEndsAt(), o.isOperational(now), days,
                    o.getCreatedAt());
        }
    }

    public record PaymentResponse(UUID id, UUID organizationId, String organizationName, PlanResponse plan, int months,
                                  BigDecimal amount, String currency, String transactionId, String paymentMethod,
                                  String payerName, LocalDate paymentDate, String note, UUID receiptFileId,
                                  String receiptFileName, SubscriptionPaymentStatus status, String reviewNote,
                                  Instant reviewedAt, Instant periodStart, Instant periodEnd, Instant createdAt) {
        public static PaymentResponse from(SubscriptionPayment p) {
            return new PaymentResponse(p.getId(), p.getOrganization().getId(), p.getOrganization().getName(),
                    PlanResponse.from(p.getPlan()), p.getMonths(), p.getAmount(), p.getCurrency(), p.getTransactionId(),
                    p.getPaymentMethod(), p.getPayerName(), p.getPaymentDate(), p.getNote(),
                    p.getReceiptFile() == null ? null : p.getReceiptFile().getId(),
                    p.getReceiptFile() == null ? null : p.getReceiptFile().getOriginalName(),
                    p.getStatus(), p.getReviewNote(), p.getReviewedAt(), p.getPeriodStart(), p.getPeriodEnd(), p.getCreatedAt());
        }
    }

    public record SubscriptionOverview(OrganizationSummary organization, List<PlanResponse> plans,
                                       List<PaymentResponse> payments, boolean hasPendingPayment,
                                       Map<String, Object> paymentOptions) {}
}
