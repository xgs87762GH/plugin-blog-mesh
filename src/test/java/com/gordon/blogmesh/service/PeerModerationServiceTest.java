package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.extension.RemotePostCard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class PeerModerationServiceTest {

    @Mock
    ReactiveExtensionClient client;
    @Mock
    PeerPurgeService peerPurgeService;

    PeerModerationService service;

    @BeforeEach
    void setUp() {
        service = new PeerModerationService(client, peerPurgeService);
    }

    @Test
    void blockSetsStatusAndCascades() {
        MeshPeer peer = peer("peer-a", "connected", "node-a");
        when(client.fetch(MeshPeer.class, "peer-a")).thenReturn(Mono.just(peer));
        when(peerPurgeService.deleteCardsByPeerNodeId("node-a")).thenReturn(Mono.empty());
        when(peerPurgeService.deleteConnection("peer-a")).thenReturn(Mono.empty());
        when(client.update(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service.block("peer-a"))
            .assertNext(updated -> {
                assertEquals("blocked", updated.getSpec().getStatus());
            })
            .verifyComplete();
    }

    @Test
    void unblockReturnsToDiscovered() {
        MeshPeer peer = peer("peer-a", "blocked", "node-a");
        when(client.fetch(MeshPeer.class, "peer-a")).thenReturn(Mono.just(peer));
        when(client.update(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service.unblock("peer-a"))
            .assertNext(updated -> assertEquals("discovered", updated.getSpec().getStatus()))
            .verifyComplete();
    }

    private static MeshPeer peer(String name, String status, String nodeId) {
        MeshPeer peer = new MeshPeer();
        Metadata metadata = new Metadata();
        metadata.setName(name);
        peer.setMetadata(metadata);
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setStatus(status);
        spec.setNodeId(nodeId);
        peer.setSpec(spec);
        return peer;
    }
}
