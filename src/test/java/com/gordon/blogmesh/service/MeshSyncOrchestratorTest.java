package com.gordon.blogmesh.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class MeshSyncOrchestratorTest {

    @Mock
    ReactiveExtensionClient client;
    @Mock
    PostSyncService postSyncService;
    @Mock
    GossipDiscoveryService gossipDiscoveryService;

    MeshSyncOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        orchestrator = new MeshSyncOrchestrator(client, postSyncService, gossipDiscoveryService);
    }

    @Test
    void syncPeerWithGossipRunsPostsThenDiscovery() {
        MeshPeer peer = peer("p1", "http://halo-b:8090", PeerStatus.CONNECTED.value());
        when(postSyncService.syncPeer(peer)).thenReturn(Mono.empty());
        when(gossipDiscoveryService.discoverFrom(peer)).thenReturn(Mono.just(2));

        StepVerifier.create(orchestrator.syncPeerWithGossip(peer)).verifyComplete();

        verify(postSyncService).syncPeer(peer);
        verify(gossipDiscoveryService).discoverFrom(peer);
    }

    @Test
    void refreshDiscoveryOnlyTouchesConnectedPeers() {
        MeshConnection conn = connection("p1");
        MeshPeer connected = peer("p1", "http://halo-b:8090", PeerStatus.CONNECTED.value());
        Set<String> known = ConcurrentHashMap.newKeySet();
        known.add("local");

        when(gossipDiscoveryService.loadKnownNodeIds()).thenReturn(Mono.just(known));
        when(client.listAll(any(), any(), any())).thenReturn(Flux.just(conn));
        when(client.fetch(MeshPeer.class, "p1")).thenReturn(Mono.just(connected));
        when(gossipDiscoveryService.discoverFrom(connected, known)).thenReturn(Mono.just(1));

        StepVerifier.create(orchestrator.refreshDiscovery())
            .assertNext(result -> {
                org.junit.jupiter.api.Assertions.assertEquals(1, result.getCreated());
                org.junit.jupiter.api.Assertions.assertEquals(1, result.getQueriedPeers());
            })
            .verifyComplete();
    }

    private static MeshPeer peer(String name, String baseUrl, String status) {
        MeshPeer peer = new MeshPeer();
        Metadata metadata = new Metadata();
        metadata.setName(name);
        peer.setMetadata(metadata);
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setBaseUrl(baseUrl);
        spec.setStatus(status);
        peer.setSpec(spec);
        return peer;
    }

    private static MeshConnection connection(String peerName) {
        MeshConnection conn = new MeshConnection();
        Metadata metadata = new Metadata();
        metadata.setName(peerName);
        conn.setMetadata(metadata);
        MeshConnection.Spec spec = new MeshConnection.Spec();
        spec.setPeerName(peerName);
        conn.setSpec(spec);
        return conn;
    }
}
