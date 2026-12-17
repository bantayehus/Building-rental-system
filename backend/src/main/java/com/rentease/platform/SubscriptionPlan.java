package com.rentease.platform;

import com.rentease.common.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "subscription_plan")
public class SubscriptionPlan extends BaseEntity {

    @Column(nullable = false, unique = true)
    private String name;
    private String description;
    @Column(name = "monthly_price", nullable = false)
    private BigDecimal monthlyPrice;
    @Column(nullable = false)
    private String currency = "ETB";
    @Column(name = "max_buildings")
    private Integer maxBuildings;
    @Column(name = "max_units")
    private Integer maxUnits;
    @Column(name = "max_users")
    private Integer maxUsers;
    /** Monthly fee for each building beyond the ones the plan includes. */
    @Column(name = "extra_building_fee", nullable = false)
    private java.math.BigDecimal extraBuildingFee = java.math.BigDecimal.ZERO;
    private String features;
    @Column(nullable = false)
    private boolean active = true;
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getMonthlyPrice() { return monthlyPrice; }
    public void setMonthlyPrice(BigDecimal monthlyPrice) { this.monthlyPrice = monthlyPrice; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public Integer getMaxBuildings() { return maxBuildings; }
    public void setMaxBuildings(Integer maxBuildings) { this.maxBuildings = maxBuildings; }
    public Integer getMaxUnits() { return maxUnits; }
    public void setMaxUnits(Integer maxUnits) { this.maxUnits = maxUnits; }
    public Integer getMaxUsers() { return maxUsers; }
    public void setMaxUsers(Integer maxUsers) { this.maxUsers = maxUsers; }
    public String getFeatures() { return features; }
    public void setFeatures(String features) { this.features = features; }
    public java.math.BigDecimal getExtraBuildingFee() { return extraBuildingFee; }
    public void setExtraBuildingFee(java.math.BigDecimal v) { this.extraBuildingFee = v == null ? java.math.BigDecimal.ZERO : v; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
