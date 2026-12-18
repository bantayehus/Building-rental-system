package com.rentease.organization;

import com.rentease.common.BaseEntity;
import com.rentease.platform.SubscriptionPlan;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** A SaaS customer: one building owner or property company. Platform-level table. */
@Entity
@Table(name = "organization")
public class Organization extends BaseEntity {

    @Column(nullable = false)
    private String name;
    @Column(nullable = false, unique = true)
    private String slug;
    private String email;
    private String tin;
    private String phone;
    private String address;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrganizationStatus status;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "plan_id")
    private SubscriptionPlan plan;

    @Column(name = "subscription_ends_at")
    private Instant subscriptionEndsAt;

    // ---- Terms agreed in the contract with the system owner ----
    /** Base monthly fee (covers {@link #includedBuildings} buildings). */
    @Column(name = "monthly_fee")
    private BigDecimal monthlyFee;
    /** Buildings covered by the base fee; null = unlimited. */
    @Column(name = "included_buildings")
    private Integer includedBuildings;
    /** Monthly fee for each building beyond the included ones. */
    @Column(name = "extra_building_fee", nullable = false)
    private BigDecimal extraBuildingFee = BigDecimal.ZERO;
    /** Buildings the owner may register now; null = unlimited. */
    @Column(name = "licensed_buildings")
    private Integer licensedBuildings;
    /** How often the owner pays: 1 = monthly, 3 = quarterly, 12 = yearly... */
    @Column(name = "billing_period_months", nullable = false)
    private int billingPeriodMonths = 1;
    @Column(name = "contract_signed_on")
    private LocalDate contractSignedOn;
    /** Extra terms agreed with this owner, printed on the agreement. */
    @Column(name = "special_terms")
    private String specialTerms;
    /** Last day of the free trial given at registration (null = no trial). */
    @Column(name = "trial_ends_on")
    private LocalDate trialEndsOn;

    /** Monthly amount for the base fee plus every extra licensed building. */
    public BigDecimal monthlyCharge() {
        BigDecimal base = monthlyFee == null ? BigDecimal.ZERO : monthlyFee;
        if (licensedBuildings == null || includedBuildings == null) return base;
        int extra = Math.max(0, licensedBuildings - includedBuildings);
        return base.add(extraBuildingFee.multiply(BigDecimal.valueOf(extra)));
    }

    /** The amount for one billing period. */
    public BigDecimal periodCharge() {
        return monthlyCharge().multiply(BigDecimal.valueOf(billingPeriodMonths));
    }

    /** True when the organization may use the business features right now. */
    public boolean isOperational(Instant now) {
        return status == OrganizationStatus.ACTIVE && subscriptionEndsAt != null && subscriptionEndsAt.isAfter(now);
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public OrganizationStatus getStatus() { return status; }
    public void setStatus(OrganizationStatus status) { this.status = status; }
    public SubscriptionPlan getPlan() { return plan; }
    public void setPlan(SubscriptionPlan plan) { this.plan = plan; }
    public Instant getSubscriptionEndsAt() { return subscriptionEndsAt; }
    public String getTin() { return tin; }
    public void setTin(String tin) { this.tin = tin; }
    public BigDecimal getMonthlyFee() { return monthlyFee; }
    public void setMonthlyFee(BigDecimal monthlyFee) { this.monthlyFee = monthlyFee; }
    public Integer getIncludedBuildings() { return includedBuildings; }
    public void setIncludedBuildings(Integer includedBuildings) { this.includedBuildings = includedBuildings; }
    public BigDecimal getExtraBuildingFee() { return extraBuildingFee; }
    public void setExtraBuildingFee(BigDecimal extraBuildingFee) { this.extraBuildingFee = extraBuildingFee == null ? BigDecimal.ZERO : extraBuildingFee; }
    public Integer getLicensedBuildings() { return licensedBuildings; }
    public void setLicensedBuildings(Integer licensedBuildings) { this.licensedBuildings = licensedBuildings; }
    public int getBillingPeriodMonths() { return billingPeriodMonths; }
    public void setBillingPeriodMonths(int billingPeriodMonths) { this.billingPeriodMonths = billingPeriodMonths; }
    public LocalDate getContractSignedOn() { return contractSignedOn; }
    public void setContractSignedOn(LocalDate contractSignedOn) { this.contractSignedOn = contractSignedOn; }
    public void setSubscriptionEndsAt(Instant subscriptionEndsAt) { this.subscriptionEndsAt = subscriptionEndsAt; }
    public String getSpecialTerms() { return specialTerms; }
    public void setSpecialTerms(String specialTerms) { this.specialTerms = specialTerms == null || specialTerms.isBlank() ? null : specialTerms.trim(); }
    public LocalDate getTrialEndsOn() { return trialEndsOn; }
    public void setTrialEndsOn(LocalDate trialEndsOn) { this.trialEndsOn = trialEndsOn; }
}
