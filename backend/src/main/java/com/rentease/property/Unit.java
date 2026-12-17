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
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "floor_id")
    private Floor floor;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private UnitKind kind = UnitKind.UNIT;
    @Column(name = "event_price") private BigDecimal eventPrice;
    @Enumerated(EnumType.STRING)
    @Column(name = "event_price_unit") private EventPriceUnit eventPriceUnit;
    private Integer capacity;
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
    public Floor getFloor() { return floor; }
    public void setFloor(Floor floor) { this.floor = floor; }
    public UnitKind getKind() { return kind; }
    public void setKind(UnitKind kind) { this.kind = kind; }
    public BigDecimal getEventPrice() { return eventPrice; }
    public void setEventPrice(BigDecimal eventPrice) { this.eventPrice = eventPrice; }
    public EventPriceUnit getEventPriceUnit() { return eventPriceUnit; }
    public void setEventPriceUnit(EventPriceUnit eventPriceUnit) { this.eventPriceUnit = eventPriceUnit; }
    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }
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
