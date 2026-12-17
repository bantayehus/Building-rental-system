package com.rentease.contract;

public enum ContractStatus {
    /** Prepared, can still be edited; not yet signed. */
    DRAFT,
    /** Signed by both sides; this is the agreement in force. */
    SIGNED,
    /** Replaced by a newer signed version (for example after the terms changed). */
    SUPERSEDED
}
