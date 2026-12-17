package com.rentease.property;

/** What the event price of an event space is charged per. */
public enum EventPriceUnit {
    EVENT, DAY, HALF_DAY, HOUR;

    public String label() {
        return switch (this) {
            case EVENT -> "event";
            case DAY -> "day";
            case HALF_DAY -> "half day";
            case HOUR -> "hour";
        };
    }
}
