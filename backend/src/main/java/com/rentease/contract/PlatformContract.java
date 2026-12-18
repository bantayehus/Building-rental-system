package com.rentease.contract;

import com.rentease.common.BaseEntity;
import com.rentease.organization.Organization;
import com.rentease.platform.SubscriptionPlan;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The agreement between the system owner and a building owner, with a snapshot of the agreed terms. */
@Entity
@Table(name = "platform_contract")
public class PlatformContract extends BaseEntity {

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "org_id")
    private Organization organization;
    @Column(name = "contract_number", nullable = false, unique = true) private String contractNumber;
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "plan_id")
    private SubscriptionPlan plan;
    @Column(name = "monthly_fee", nullable = false) private BigDecimal monthlyFee;
    @Column(nullable = false) private String currency;
    @Column(name = "included_buildings") private Integer includedBuildings;
    @Column(name = "extra_building_fee", nullable = false) private BigDecimal extraBuildingFee = BigDecimal.ZERO;
    @Column(name = "licensed_buildings") private Integer licensedBuildings;
    @Column(name = "billing_period_months", nullable = false) private int billingPeriodMonths;
    @Column(name = "start_date", nullable = false) private LocalDate startDate;
    @Column(nullable = false) private String title;
    @Column(nullable = false) private String body;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private ContractStatus status = ContractStatus.DRAFT;
    @Column(name = "owner_signatory") private String ownerSignatory;
    @Column(name = "platform_signatory") private String platformSignatory;
    @Column(name = "signed_on") private LocalDate signedOn;
    @Column(name = "accepted_online", nullable = false) private boolean acceptedOnline;
    /** When the agreement was shared with the owner in the app (null = not yet visible to them). */
    @Column(name = "shared_at") private java.time.Instant sharedAt;
    @Column(name = "special_terms") private String specialTerms;

    public Organization getOrganization() { return organization; }
    public void setOrganization(Organization organization) { this.organization = organization; }
    public String getContractNumber() { return contractNumber; }
    public void setContractNumber(String contractNumber) { this.contractNumber = contractNumber; }
    public SubscriptionPlan getPlan() { return plan; }
    public void setPlan(SubscriptionPlan plan) { this.plan = plan; }
    public BigDecimal getMonthlyFee() { return monthlyFee; }
    public void setMonthlyFee(BigDecimal monthlyFee) { this.monthlyFee = monthlyFee; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public Integer getIncludedBuildings() { return includedBuildings; }
    public void setIncludedBuildings(Integer includedBuildings) { this.includedBuildings = includedBuildings; }
    public BigDecimal getExtraBuildingFee() { return extraBuildingFee; }
    public void setExtraBuildingFee(BigDecimal extraBuildingFee) { this.extraBuildingFee = extraBuildingFee; }
    public Integer getLicensedBuildings() { return licensedBuildings; }
    public void setLicensedBuildings(Integer licensedBuildings) { this.licensedBuildings = licensedBuildings; }
    public int getBillingPeriodMonths() { return billingPeriodMonths; }
    public void setBillingPeriodMonths(int billingPeriodMonths) { this.billingPeriodMonths = billingPeriodMonths; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public ContractStatus getStatus() { return status; }
    public void setStatus(ContractStatus status) { this.status = status; }
    public String getOwnerSignatory() { return ownerSignatory; }
    public void setOwnerSignatory(String ownerSignatory) { this.ownerSignatory = ownerSignatory; }
    public String getPlatformSignatory() { return platformSignatory; }
    public void setPlatformSignatory(String platformSignatory) { this.platformSignatory = platformSignatory; }
    public LocalDate getSignedOn() { return signedOn; }
    public void setSignedOn(LocalDate signedOn) { this.signedOn = signedOn; }
    public boolean isAcceptedOnline() { return acceptedOnline; }
    public void setAcceptedOnline(boolean acceptedOnline) { this.acceptedOnline = acceptedOnline; }
    public java.time.Instant getSharedAt() { return sharedAt; }
    public void setSharedAt(java.time.Instant sharedAt) { this.sharedAt = sharedAt; }
    public String getSpecialTerms() { return specialTerms; }
    public void setSpecialTerms(String specialTerms) { this.specialTerms = specialTerms; }
}
