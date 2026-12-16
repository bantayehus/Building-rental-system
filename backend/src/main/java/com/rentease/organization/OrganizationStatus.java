package com.rentease.organization;

public enum OrganizationStatus {
    /** Registered, no subscription payment submitted yet. */
    PENDING_PAYMENT,
    /** A payment was submitted and waits for the system owner's approval. */
    PENDING_APPROVAL,
    /** Paid and within the subscription period (or trial). */
    ACTIVE,
    /** The subscription period ended. */
    EXPIRED,
    /** Blocked by the system owner. */
    SUSPENDED
}
