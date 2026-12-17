package com.rentease.organization;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {
    boolean existsBySlug(String slug);

    long countByStatus(OrganizationStatus status);

    @Query("select o from Organization o where (:status is null or o.status = :status) and " +
           "(:q is null or lower(o.name) like :q or lower(coalesce(o.email, '')) like :q or lower(o.slug) like :q or coalesce(o.phone, '') like :q)")
    Page<Organization> search(@Param("status") OrganizationStatus status, @Param("q") String q, Pageable pageable);

    List<Organization> findByStatus(OrganizationStatus status);

    /** Buildings the organization has registered (read across tenants, for licence checks and the platform console). */
    @Query(value = "select count(*) from building where org_id = :orgId", nativeQuery = true)
    long countBuildings(@Param("orgId") UUID orgId);

    @Query(value = "select count(*) from unit where org_id = :orgId", nativeQuery = true)
    long countUnits(@Param("orgId") UUID orgId);

    @Query("select o from Organization o where o.status = com.rentease.organization.OrganizationStatus.ACTIVE " +
           "and o.subscriptionEndsAt is not null and o.subscriptionEndsAt <= :now")
    List<Organization> findActiveExpiredBy(@Param("now") Instant now);
}
