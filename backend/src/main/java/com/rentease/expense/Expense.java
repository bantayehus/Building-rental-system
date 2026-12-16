package com.rentease.expense;

import com.rentease.common.TenantEntity;
import com.rentease.property.Building;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "expense")
public class Expense extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id")
    private Building building;
    @Column(nullable = false) private String category;
    @Column(nullable = false) private BigDecimal amount;
    @Column(name = "expense_date", nullable = false) private LocalDate expenseDate;
    private String vendor;
    private String description;
    @Column(name = "receipt_file_id") private UUID receiptFileId;

    public Building getBuilding() { return building; }
    public void setBuilding(Building building) { this.building = building; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public LocalDate getExpenseDate() { return expenseDate; }
    public void setExpenseDate(LocalDate expenseDate) { this.expenseDate = expenseDate; }
    public String getVendor() { return vendor; }
    public void setVendor(String vendor) { this.vendor = vendor; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public UUID getReceiptFileId() { return receiptFileId; }
    public void setReceiptFileId(UUID receiptFileId) { this.receiptFileId = receiptFileId; }
}
