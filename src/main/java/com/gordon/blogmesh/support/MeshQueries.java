package com.gordon.blogmesh.support;

import static run.halo.app.extension.index.query.Queries.equal;

import run.halo.app.extension.ListOptions;

/**
 * Indexed ListOptions helpers for mesh Extensions.
 */
public final class MeshQueries {

    private MeshQueries() {}

    public static ListOptions peerNodeId(String nodeId) {
        return ListOptions.builder()
            .fieldQuery(equal("spec.peerNodeId", nodeId))
            .build();
    }

    public static ListOptions peerStatus(String status) {
        return ListOptions.builder()
            .fieldQuery(equal("spec.status", status))
            .build();
    }

    public static ListOptions displayEnabled(boolean enabled) {
        return ListOptions.builder()
            .fieldQuery(equal("spec.displayEnabled", enabled))
            .build();
    }

    public static ListOptions all() {
        return new ListOptions();
    }
}
