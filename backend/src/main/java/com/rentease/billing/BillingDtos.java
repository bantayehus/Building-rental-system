package com.rentease.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class BillingDtos {
    private BillingDtos() {}

    public record ItemDto(@NotBlank @Size(max = 300) String description, @NotNull @DecimalMin("0.01") BigDecimal amount) {}

    public record ManualInvoiceRequest(@NotNull UUID renterId, UUID leaseId, @NotNull LocalDate dueDate,
                                       @NotEmpty @Valid List<ItemDto> items, Boolean applyTax,
                                       @Size(max = 1000) String notes) {}

    public record PaymentRequest(@NotNull UUID invoiceId, @NotNull @DecimalMin("0.01") BigDecimal amount,
                                 @NotBlank @Size(max = 80) String method, @Size(max = 150) String reference,
                                 @NotNull LocalDate paidOn, @Size(max = 1000) String notes) {}

    public record GenerateResult(int invoicesCreated, int leasesChecked, List<String> invoiceNumbers) {}

    public record InvoiceResponse(UUID id, String invoiceNumber, UUID renterId, String renterName, String renterPhone,
                                  UUID leaseId, String unitNumber, String buildingName, LocalDate periodStart,
                                  LocalDate periodEnd, LocalDate issueDate, LocalDate dueDate, BigDecimal subtotal,
                                  BigDecimal taxAmount, BigDecimal lateFee, BigDecimal total, BigDecimal paidAmount,
                                  BigDecimal balance, InvoiceStatus status, String notes, List<ItemDto> items,
                                  List<PaymentResponse> payments, Instant createdAt) {
        public static InvoiceResponse from(Invoice i, List<PaymentResponse> payments) {
            var l = i.getLease();
            return new InvoiceResponse(i.getId(), i.getInvoiceNumber(), i.getRenter().getId(), i.getRenter().getFullName(),
                    i.getRenter().getPhone(), l == null ? null : l.getId(), l == null ? null : l.getUnit().getUnitNumber(),
                    l == null ? null : l.getUnit().getBuilding().getName(), i.getPeriodStart(), i.getPeriodEnd(),
                    i.getIssueDate(), i.getDueDate(), i.getSubtotal(), i.getTaxAmount(), i.getLateFee(), i.getTotal(),
                    i.getPaidAmount(), i.balance(), i.getStatus(), i.getNotes(),
                    i.getItems().stream().map(x -> new ItemDto(x.getDescription(), x.getAmount())).toList(),
                    payments, i.getCreatedAt());
        }
    }

    public record PaymentResponse(UUID id, String receiptNumber, UUID invoiceId, String invoiceNumber, UUID renterId,
                                  String renterName, BigDecimal amount, String method, String reference,
                                  LocalDate paidOn, String notes, Instant createdAt) {
        public static PaymentResponse from(RentPayment p) {
            return new PaymentResponse(p.getId(), p.getReceiptNumber(), p.getInvoice().getId(),
                    p.getInvoice().getInvoiceNumber(), p.getRenter().getId(), p.getRenter().getFullName(), p.getAmount(),
                    p.getMethod(), p.getReference(), p.getPaidOn(), p.getNotes(), p.getCreatedAt());
        }
    }
}
