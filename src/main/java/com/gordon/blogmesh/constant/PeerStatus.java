package com.gordon.blogmesh.constant;

/**
 * MeshPeer.spec.status values persisted on the Extension.
 */
public enum PeerStatus {
    DISCOVERED("discovered"),
    CONNECTED("connected"),
    DEGRADED("degraded");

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

    public static boolean isDegraded(String raw) {
        return DEGRADED.matches(raw);
    }

    /** Health recovery / soft-offline markers that should return to connected. */
    public static boolean isRecoverableToConnected(String raw) {
        return isDegraded(raw) || "offline".equalsIgnoreCase(raw);
    }
}
