package com.rentease.lease;

import com.rentease.common.TenantEntity;
import com.rentease.property.Unit;
import com.rentease.renter.Renter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "lease")
public class Lease extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id")
    private Unit unit;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "renter_id")
    private Renter renter;
    @Column(name = "start_date", nullable = false) private LocalDate startDate;
    @Column(name = "end_date", nullable = false) private LocalDate endDate;
    @Column(name = "monthly_rent", nullable = false) private BigDecimal monthlyRent;
    @Column(nullable = false) private BigDecimal deposit = BigDecimal.ZERO;
    @Column(name = "billing_cycle_months", nullable = false) private int billingCycleMonths = 1;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private LeaseStatus status = LeaseStatus.DRAFT;
    private String terms;
    /** The last day already covered by an invoice; null before the first invoice. */
    @Column(name = "invoiced_until") private LocalDate invoicedUntil;
    @Column(name = "terminated_at") private LocalDate terminatedAt;
    /** Months paid in advance at signing (the first invoice covers them); null = one billing cycle. */
    @Column(name = "initial_months") private Integer initialMonths;
    /** true = the deposit is invoiced separately when the lease is activated. */
    @Column(name = "collect_deposit", nullable = false) private boolean collectDeposit;
    @Column(name = "deposit_invoiced", nullable = false) private boolean depositInvoiced;
    @Column(name = "agreement_number") private String agreementNumber;
    @Column(name = "signed_on") private LocalDate signedOn;

    public Unit getUnit() { return unit; }
    public void setUnit(Unit unit) { this.unit = unit; }
    public Renter getRenter() { return renter; }
    public void setRenter(Renter renter) { this.renter = renter; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public BigDecimal getMonthlyRent() { return monthlyRent; }
    public void setMonthlyRent(BigDecimal monthlyRent) { this.monthlyRent = monthlyRent; }
    public BigDecimal getDeposit() { return deposit; }
    public void setDeposit(BigDecimal deposit) { this.deposit = deposit; }
    public int getBillingCycleMonths() { return billingCycleMonths; }
    public void setBillingCycleMonths(int billingCycleMonths) { this.billingCycleMonths = billingCycleMonths; }
    public LeaseStatus getStatus() { return status; }
    public void setStatus(LeaseStatus status) { this.status = status; }
    public String getTerms() { return terms; }
    public void setTerms(String terms) { this.terms = terms; }
    public LocalDate getInvoicedUntil() { return invoicedUntil; }
    public void setInvoicedUntil(LocalDate invoicedUntil) { this.invoicedUntil = invoicedUntil; }
    public LocalDate getTerminatedAt() { return terminatedAt; }
    public void setTerminatedAt(LocalDate terminatedAt) { this.terminatedAt = terminatedAt; }
    public Integer getInitialMonths() { return initialMonths; }
    public void setInitialMonths(Integer initialMonths) { this.initialMonths = initialMonths; }
    public boolean isCollectDeposit() { return collectDeposit; }
    public void setCollectDeposit(boolean collectDeposit) { this.collectDeposit = collectDeposit; }
    public boolean isDepositInvoiced() { return depositInvoiced; }
    public void setDepositInvoiced(boolean depositInvoiced) { this.depositInvoiced = depositInvoiced; }
    public String getAgreementNumber() { return agreementNumber; }
    public void setAgreementNumber(String agreementNumber) { this.agreementNumber = agreementNumber; }
    public LocalDate getSignedOn() { return signedOn; }
    public void setSignedOn(LocalDate signedOn) { this.signedOn = signedOn; }

    /** Months covered by the first invoice. */
    public int firstPeriodMonths() {
        return initialMonths == null || initialMonths < 1 ? billingCycleMonths : initialMonths;
    }
}
