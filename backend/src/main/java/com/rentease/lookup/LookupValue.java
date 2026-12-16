package com.rentease.lookup;

import com.rentease.common.TenantEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "lookup_value")
public class LookupValue extends TenantEntity {
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LookupCategory category;
    @Column(nullable = false)
    private String code;
    @Column(nullable = false)
    private String label;
    @Column(nullable = false)
    private boolean active = true;
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public LookupCategory getCategory() { return category; }
    public void setCategory(LookupCategory category) { this.category = category; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
