package com.rentease.property;

import com.rentease.common.TenantEntity;
import jakarta.persistence.*;

/** A floor of a building. Units, whole-floor spaces and event halls sit on a floor. */
@Entity
@Table(name = "floor")
public class Floor extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "building_id")
    private Building building;
    @Column(name = "floor_number", nullable = false) private int floorNumber;
    @Column(nullable = false) private String name;
    private String description;

    public Building getBuilding() { return building; }
    public void setBuilding(Building building) { this.building = building; }
    public int getFloorNumber() { return floorNumber; }
    public void setFloorNumber(int floorNumber) { this.floorNumber = floorNumber; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public static String defaultName(int n) {
        if (n == 0) return "Ground floor";
        if (n < 0) return "Basement " + Math.abs(n);
        return "Floor " + n;
    }
}
