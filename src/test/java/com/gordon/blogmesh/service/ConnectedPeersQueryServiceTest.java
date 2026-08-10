package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.dto.PeerCardDto;
import com.gordon.blogmesh.extension.MeshPeer;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class ConnectedPeersQueryServiceTest {

    @Mock
    ReactiveExtensionClient client;

    ConnectedPeersQueryService service;

    @BeforeEach
    void setUp() {
        service = new ConnectedPeersQueryService(client);
    }

    @Test
    void omitsSubhealthyPeersFromGossipAds() {
        MeshPeer healthy = peer("ok", "https://ok.example", 0);
        MeshPeer sick = peer("sick", "https://sick.example", 2);
        when(client.listAll(eq(MeshPeer.class), any(ListOptions.class), any()))
            .thenReturn(Flux.just(healthy, sick));

        StepVerifier.create(service.listConnectedPeerCards())
            .assertNext(list -> {
                assertEquals(1, list.size());
                PeerCardDto card = list.get(0);
                assertEquals("ok-node", card.getNodeId());
            })
            .verifyComplete();
    }

    private static MeshPeer peer(String name, String baseUrl, int failCount) {
        MeshPeer peer = new MeshPeer();
        Metadata metadata = new Metadata();
        metadata.setName(name);
        metadata.setAnnotations(new HashMap<>());
        if (failCount > 0) {
            metadata.getAnnotations().put(PeerHealthService.FAIL_COUNT_ANNO, String.valueOf(failCount));
        }
        peer.setMetadata(metadata);
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setNodeId(name + "-node");
        spec.setBaseUrl(baseUrl);
        spec.setDisplayName(name);
        spec.setStatus("connected");
        peer.setSpec(spec);
        return peer;
    }
}
