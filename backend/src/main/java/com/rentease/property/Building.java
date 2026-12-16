package com.rentease.property;

import com.rentease.common.TenantEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "building")
public class Building extends TenantEntity {
    @Column(nullable = false) private String name;
    private String code;
    private String address;
    private String city;
    private Integer floors;
    private String description;
    @Column(nullable = false) private boolean active = true;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public Integer getFloors() { return floors; }
    public void setFloors(Integer floors) { this.floors = floors; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
