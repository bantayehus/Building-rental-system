package com.rentease.common;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import org.hibernate.annotations.TenantId;

import java.util.UUID;

/**
 * Base class for every business table. Hibernate fills {@code org_id} from the current
 * tenant on insert and adds {@code org_id = :tenant} to every query automatically.
 */
@MappedSuperclass
public abstract class TenantEntity extends BaseEntity {

    @TenantId
    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    public UUID getOrgId() { return orgId; }
}
