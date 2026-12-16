package com.rentease.expense;

import com.rentease.common.ApiException;
import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.property.PropertyService;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
public class ExpenseService {

    private final ExpenseRepository repo;
    private final PropertyService property;

    public ExpenseService(ExpenseRepository repo, PropertyService property) {
        this.repo = repo;
        this.property = property;
    }

    public record ExpenseRequest(UUID buildingId, @NotBlank @Size(max = 80) String category,
                                 @NotNull @DecimalMin("0.01") BigDecimal amount, @NotNull LocalDate expenseDate,
                                 @Size(max = 200) String vendor, @Size(max = 1000) String description, UUID receiptFileId) {}

    public record ExpenseResponse(UUID id, UUID buildingId, String buildingName, String category, BigDecimal amount,
                                  LocalDate expenseDate, String vendor, String description, UUID receiptFileId,
                                  Instant createdAt) {
        static ExpenseResponse from(Expense e) {
            return new ExpenseResponse(e.getId(), e.getBuilding() == null ? null : e.getBuilding().getId(),
                    e.getBuilding() == null ? null : e.getBuilding().getName(), e.getCategory(), e.getAmount(),
                    e.getExpenseDate(), e.getVendor(), e.getDescription(), e.getReceiptFileId(), e.getCreatedAt());
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> list(UUID buildingId, String category, LocalDate from, LocalDate to, String q, int page, int size) {
        return PageResponse.of(repo.search(buildingId, category, from, to, Pages.like(q),
                Pages.of(page, size, Sort.by(Sort.Direction.DESC, "expenseDate"))), ExpenseResponse::from);
    }

    @Transactional
    public ExpenseResponse create(ExpenseRequest r) {
        Expense e = new Expense();
        apply(e, r);
        return ExpenseResponse.from(repo.save(e));
    }

    @Transactional
    public ExpenseResponse update(UUID id, ExpenseRequest r) {
        Expense e = repo.findById(id).orElseThrow(() -> ApiException.notFound("Expense"));
        apply(e, r);
        return ExpenseResponse.from(e);
    }

    @Transactional
    public void delete(UUID id) {
        repo.delete(repo.findById(id).orElseThrow(() -> ApiException.notFound("Expense")));
    }

    private void apply(Expense e, ExpenseRequest r) {
        if (r.expenseDate().isAfter(LocalDate.now())) throw ApiException.badRequest("FUTURE_DATE", "The expense date cannot be in the future");
        e.setBuilding(r.buildingId() == null ? null : property.building(r.buildingId()));
        e.setCategory(r.category().trim());
        e.setAmount(r.amount());
        e.setExpenseDate(r.expenseDate());
        e.setVendor(r.vendor());
        e.setDescription(r.description());
        e.setReceiptFileId(r.receiptFileId());
    }
}
