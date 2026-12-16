package com.rentease.renter;

import com.rentease.common.TenantEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "renter")
public class Renter extends TenantEntity {
    @Enumerated(EnumType.STRING)
    @Column(name = "renter_type", nullable = false) private RenterType renterType = RenterType.INDIVIDUAL;
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(nullable = false) private String phone;
    private String email;
    @Column(name = "id_type") private String idType;
    @Column(name = "id_number") private String idNumber;
    private String tin;
    private String address;
    @Column(name = "emergency_contact") private String emergencyContact;
    private String notes;

    public RenterType getRenterType() { return renterType; }
    public void setRenterType(RenterType renterType) { this.renterType = renterType; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getIdType() { return idType; }
    public void setIdType(String idType) { this.idType = idType; }
    public String getIdNumber() { return idNumber; }
    public void setIdNumber(String idNumber) { this.idNumber = idNumber; }
    public String getTin() { return tin; }
    public void setTin(String tin) { this.tin = tin; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getEmergencyContact() { return emergencyContact; }
    public void setEmergencyContact(String emergencyContact) { this.emergencyContact = emergencyContact; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
