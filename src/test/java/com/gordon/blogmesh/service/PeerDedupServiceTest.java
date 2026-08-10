package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.extension.MeshPeer;
import java.util.List;
import org.junit.jupiter.api.Test;
import run.halo.app.extension.Metadata;

class PeerDedupServiceTest {

    @Test
    void purgesWeakerDuplicateSameBaseUrl() {
        MeshPeer connected = peer("peer-a", "node-a", "http://halo-a:8090", PeerStatus.CONNECTED.value());
        MeshPeer discovered = peer("peer-b", "node-b", "http://halo-a:8090/", PeerStatus.DISCOVERED.value());

        List<MeshPeer> purge = PeerDedupService.findDuplicatesToPurge(List.of(connected, discovered));
        assertEquals(1, purge.size());
        assertEquals("peer-b", purge.get(0).getMetadata().getName());
    }

    @Test
    void purgesDuplicateSameNodeId() {
        MeshPeer keep = peer("peer-keep", "same-id", "http://a:8090", PeerStatus.CONNECTED.value());
        MeshPeer dup = peer("peer-dup", "same-id", "http://b:8090", PeerStatus.DISCOVERED.value());

        List<MeshPeer> purge = PeerDedupService.findDuplicatesToPurge(List.of(keep, dup));
        assertEquals(1, purge.size());
        assertEquals("peer-dup", purge.get(0).getMetadata().getName());
    }

    @Test
    void noPurgeWhenDistinctSites() {
        MeshPeer a = peer("peer-a", "a", "http://halo-a:8090", PeerStatus.CONNECTED.value());
        MeshPeer b = peer("peer-b", "b", "http://halo-b:8090", PeerStatus.DISCOVERED.value());
        assertTrue(PeerDedupService.findDuplicatesToPurge(List.of(a, b)).isEmpty());
    }

    private static MeshPeer peer(String name, String nodeId, String baseUrl, String status) {
        MeshPeer peer = new MeshPeer();
        Metadata metadata = new Metadata();
        metadata.setName(name);
        peer.setMetadata(metadata);
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setNodeId(nodeId);
        spec.setBaseUrl(baseUrl);
        spec.setStatus(status);
        peer.setSpec(spec);
        return peer;
    }
}
