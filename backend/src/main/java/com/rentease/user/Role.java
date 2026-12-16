package com.rentease.user;

public enum Role {
    /** The system owner: manages organizations, plans and approves subscription payments. */
    SUPER_ADMIN,
    /** The building owner who registered the organization. */
    OWNER,
    MANAGER,
    ACCOUNTANT,
    MAINTENANCE,
    /** A renter using the self-service portal. */
    RENTER
}
