package com.rentease.tenancy;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Holds the organization (tenant) of the current request or job.
 * NONE matches no rows; ROOT is used only by platform-wide read-only statistics.
 */
public final class TenantContext {
    public static final UUID NONE = new UUID(0L, 1L);
    public static final UUID ROOT = new UUID(0L, 0L);

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private TenantContext() {}

    public static void set(UUID orgId) { CURRENT.set(orgId); }

    public static UUID get() { return CURRENT.get(); }

    public static void clear() { CURRENT.remove(); }

    /** Runs a block as the given organization, restoring the previous tenant afterwards. */
    public static <T> T callAs(UUID orgId, Supplier<T> work) {
        UUID previous = CURRENT.get();
        CURRENT.set(orgId);
        try {
            return work.get();
        } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    public static void runAs(UUID orgId, Runnable work) {
        callAs(orgId, () -> { work.run(); return null; });
    }
}
