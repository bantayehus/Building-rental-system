package com.rentease.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

@Embeddable
public class InvoiceItem {
    @Column(nullable = false)
    private String description;
    @Column(nullable = false)
    private BigDecimal amount;

    protected InvoiceItem() {}

    public InvoiceItem(String description, BigDecimal amount) {
        this.description = description;
        this.amount = amount;
    }

    public String getDescription() { return description; }
    public BigDecimal getAmount() { return amount; }
}
