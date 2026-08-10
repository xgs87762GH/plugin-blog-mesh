package com.gordon.blogmesh.constant;

/**
 * MeshPeer lifecycle status (not health).
 * Health degradation is tracked by annotation fail-count while status stays {@link #CONNECTED}.
 */
public enum PeerStatus {
    DISCOVERED("discovered"),
    CONNECTED("connected"),
    BLOCKED("blocked");

    private final String value;

    PeerStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public boolean matches(String raw) {
        return value.equalsIgnoreCase(raw);
    }

    public static boolean isDiscovered(String raw) {
        return DISCOVERED.matches(raw);
    }

    public static boolean isConnected(String raw) {
        return CONNECTED.matches(raw);
    }

    public static boolean isBlocked(String raw) {
        return BLOCKED.matches(raw);
    }

    /** Legacy status kept for migration; treat as connected for quota/UI. */
    public static boolean isLegacyDegraded(String raw) {
        return "degraded".equalsIgnoreCase(raw) || "offline".equalsIgnoreCase(raw);
    }

    /** Counts against maxConnectPeers. */
    public static boolean countsTowardConnectionLimit(String raw) {
        return isConnected(raw) || isLegacyDegraded(raw);
    }

    /** Manual connect allowed (not blocked). */
    public static boolean allowsConnect(String raw) {
        return raw == null || isDiscovered(raw) || countsTowardConnectionLimit(raw);
    }

    /** Normalize legacy health statuses back to connected. */
    public static String normalizeLifecycle(String raw) {
        if (isLegacyDegraded(raw)) {
            return CONNECTED.value();
        }
        return raw;
    }
}
