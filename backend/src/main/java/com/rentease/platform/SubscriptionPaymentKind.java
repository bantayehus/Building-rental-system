package com.rentease.platform;

/** What a subscription payment pays for. */
public enum SubscriptionPaymentKind {
    /** One or more billing periods of the subscription. */
    SUBSCRIPTION,
    /** Licences for additional buildings for the rest of the paid period. */
    EXTRA_BUILDINGS
}
