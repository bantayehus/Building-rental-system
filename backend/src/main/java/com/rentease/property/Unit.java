package com.rentease.property;

import com.rentease.common.TenantEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "unit")
public class Unit extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "building_id")
    private Building building;
    @Column(name = "unit_number", nullable = false) private String unitNumber;
    private Integer floor;
    @Column(name = "unit_type") private String unitType;
    @Column(name = "area_sqm") private BigDecimal areaSqm;
    private Integer bedrooms;
    @Column(name = "monthly_rent", nullable = false) private BigDecimal monthlyRent;
    @Column(nullable = false) private BigDecimal deposit = BigDecimal.ZERO;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private UnitStatus status = UnitStatus.VACANT;
    private String description;

    public Building getBuilding() { return building; }
    public void setBuilding(Building building) { this.building = building; }
    public String getUnitNumber() { return unitNumber; }
    public void setUnitNumber(String unitNumber) { this.unitNumber = unitNumber; }
    public Integer getFloor() { return floor; }
    public void setFloor(Integer floor) { this.floor = floor; }
    public String getUnitType() { return unitType; }
    public void setUnitType(String unitType) { this.unitType = unitType; }
    public BigDecimal getAreaSqm() { return areaSqm; }
    public void setAreaSqm(BigDecimal areaSqm) { this.areaSqm = areaSqm; }
    public Integer getBedrooms() { return bedrooms; }
    public void setBedrooms(Integer bedrooms) { this.bedrooms = bedrooms; }
    public BigDecimal getMonthlyRent() { return monthlyRent; }
    public void setMonthlyRent(BigDecimal monthlyRent) { this.monthlyRent = monthlyRent; }
    public BigDecimal getDeposit() { return deposit; }
    public void setDeposit(BigDecimal deposit) { this.deposit = deposit; }
    public UnitStatus getStatus() { return status; }
    public void setStatus(UnitStatus status) { this.status = status; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
