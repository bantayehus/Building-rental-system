package com.rentease.platform;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SubscriptionPaymentRepository extends JpaRepository<SubscriptionPayment, UUID> {

    @EntityGraph(attributePaths = {"plan", "receiptFile", "organization"})
    List<SubscriptionPayment> findByOrganizationIdOrderByCreatedAtDesc(UUID orgId);

    boolean existsByTransactionIdIgnoreCase(String transactionId);

    boolean existsByOrganizationIdAndStatus(UUID orgId, SubscriptionPaymentStatus status);

    boolean existsByPlanId(UUID planId);

    long countByStatus(SubscriptionPaymentStatus status);

    @EntityGraph(attributePaths = {"plan", "receiptFile", "organization"})
    @Query("select p from SubscriptionPayment p where (:status is null or p.status = :status) and " +
           "(:q is null or lower(p.transactionId) like :q or lower(p.organization.name) like :q)")
    Page<SubscriptionPayment> search(@Param("status") SubscriptionPaymentStatus status, @Param("q") String q, Pageable pageable);

    @Query("select coalesce(sum(p.amount), 0) from SubscriptionPayment p where p.status = com.rentease.platform.SubscriptionPaymentStatus.APPROVED " +
           "and (cast(:from as timestamp) is null or p.reviewedAt >= :from)")
    BigDecimal approvedRevenueSince(@Param("from") Instant from);
}
