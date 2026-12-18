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
                               Integer maxBuildings, Integer maxUnits, Integer maxUsers, BigDecimal extraBuildingFee,
                               String features, boolean active, int sortOrder) {
        public static PlanResponse from(SubscriptionPlan p) {
            return p == null ? null : new PlanResponse(p.getId(), p.getName(), p.getDescription(), p.getMonthlyPrice(),
                    p.getCurrency(), p.getMaxBuildings(), p.getMaxUnits(), p.getMaxUsers(), p.getExtraBuildingFee(),
                    p.getFeatures(), p.isActive(), p.getSortOrder());
        }
    }

    /**
     * An organization with its agreed terms. {@code licensedBuildings} null means unlimited;
     * {@code periodCharge} is what one billing period costs today.
     */
    public record OrganizationSummary(UUID id, String name, String slug, String email, String phone, String address,
                                      String tin, OrganizationStatus status, PlanResponse plan, Instant subscriptionEndsAt,
                                      boolean operational, Long daysLeft, String currency, BigDecimal monthlyFee,
                                      Integer includedBuildings, BigDecimal extraBuildingFee, Integer licensedBuildings,
                                      int billingPeriodMonths, BigDecimal monthlyCharge, BigDecimal periodCharge,
                                      LocalDate contractSignedOn, Instant createdAt, String specialTerms, LocalDate trialEndsOn) {
        public static OrganizationSummary from(Organization o) {
            Instant now = Instant.now();
            Long days = o.getSubscriptionEndsAt() == null ? null
                    : Math.max(0, ChronoUnit.DAYS.between(now, o.getSubscriptionEndsAt()));
            String currency = o.getPlan() == null ? "ETB" : o.getPlan().getCurrency();
            return new OrganizationSummary(o.getId(), o.getName(), o.getSlug(), o.getEmail(), o.getPhone(), o.getAddress(),
                    o.getTin(), o.getStatus(), PlanResponse.from(o.getPlan()), o.getSubscriptionEndsAt(), o.isOperational(now),
                    days, currency, o.getMonthlyFee(), o.getIncludedBuildings(), o.getExtraBuildingFee(),
                    o.getLicensedBuildings(), o.getBillingPeriodMonths(), o.monthlyCharge(), o.periodCharge(),
                    o.getContractSignedOn(), o.getCreatedAt(), o.getSpecialTerms(), o.getTrialEndsOn());
        }
    }

    public record PaymentResponse(UUID id, UUID organizationId, String organizationName, PlanResponse plan,
                                  SubscriptionPaymentKind kind, int extraBuildings, boolean recordedByAdmin, int months,
                                  BigDecimal amount, String currency, String transactionId, String paymentMethod,
                                  String payerName, LocalDate paymentDate, String note, UUID receiptFileId,
                                  String receiptFileName, SubscriptionPaymentStatus status, String reviewNote,
                                  Instant reviewedAt, Instant periodStart, Instant periodEnd, Instant createdAt) {
        public static PaymentResponse from(SubscriptionPayment p) {
            return new PaymentResponse(p.getId(), p.getOrganization().getId(), p.getOrganization().getName(),
                    PlanResponse.from(p.getPlan()), p.getKind(), p.getExtraBuildings(), p.isRecordedByAdmin(),
                    p.getMonths(), p.getAmount(), p.getCurrency(), p.getTransactionId(),
                    p.getPaymentMethod(), p.getPayerName(), p.getPaymentDate(), p.getNote(),
                    p.getReceiptFile() == null ? null : p.getReceiptFile().getId(),
                    p.getReceiptFile() == null ? null : p.getReceiptFile().getOriginalName(),
                    p.getStatus(), p.getReviewNote(), p.getReviewedAt(), p.getPeriodStart(), p.getPeriodEnd(), p.getCreatedAt());
        }
    }

    /** What the owner sees on the subscription page, including prices worked out from the contract. */
    public record SubscriptionOverview(OrganizationSummary organization, List<PlanResponse> plans,
                                       List<PaymentResponse> payments, boolean hasPendingPayment,
                                       long buildingsUsed, int remainingMonths,
                                       Map<String, Object> paymentOptions) {}
}
