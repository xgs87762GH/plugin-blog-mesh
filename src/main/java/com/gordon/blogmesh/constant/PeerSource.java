package com.gordon.blogmesh.constant;

/**
 * MeshPeer.spec.source values.
 */
public enum PeerSource {
    MANUAL("manual"),
    GOSSIP("gossip");

    private final String value;

    PeerSource(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public boolean matches(String raw) {
        return value.equalsIgnoreCase(raw);
    }
}
