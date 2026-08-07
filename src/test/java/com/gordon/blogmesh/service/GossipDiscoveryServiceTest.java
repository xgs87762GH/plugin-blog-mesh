package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.dto.PeerCardDto;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.ParameterizedTypeReference;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class GossipDiscoveryServiceTest {

    @Mock
    PeerHttpClient peerHttpClient;
    @Mock
    ReactiveExtensionClient client;
    @Mock
    PluginSettingsService settingsService;
    @Mock
    NodeIdentityService nodeIdentityService;
    @Mock
    SsrfGuard ssrfGuard;

    GossipDiscoveryService service;

    @BeforeEach
    void setUp() {
        service = new GossipDiscoveryService(peerHttpClient, client, settingsService, nodeIdentityService, ssrfGuard);
    }

    @Test
    void createsDiscoveredPeerWithoutConnection() {
        MeshPeer source = new MeshPeer();
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setBaseUrl("https://b.example");
        source.setSpec(spec);

        MeshSettings settings = new MeshSettings();
        settings.setDiscoveryMaxPeers(200);
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        when(nodeIdentityService.nodeId()).thenReturn(Mono.just("local"));
        when(peerHttpClient.getAnonymous(any(), eq("/peers"), any(ParameterizedTypeReference.class)))
            .thenReturn(Mono.just(List.of(PeerCardDto.builder()
                .nodeId("c-node")
                .baseUrl("https://c.example")
                .siteName("C")
                .protocolVersion("1")
                .build())));
        when(client.listAll(eq(MeshPeer.class), any(ListOptions.class), any())).thenReturn(Flux.empty());
        when(ssrfGuard.normalizeAndValidate(eq("https://c.example"), anyBoolean()))
            .thenReturn(java.net.URI.create("https://c.example"));
        when(client.create(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service.discoverFrom(source))
            .expectNext(1)
            .verifyComplete();

        ArgumentCaptor<MeshPeer> captor = ArgumentCaptor.forClass(MeshPeer.class);
        verify(client).create(captor.capture());
        assertEquals("discovered", captor.getValue().getSpec().getStatus());
        assertEquals("gossip", captor.getValue().getSpec().getSource());
        verify(client, never()).create(any(MeshConnection.class));
        verify(client, never()).fetch(eq(MeshPeer.class), any());
    }

    @Test
    void skipsDuplicateNodeIdInSharedKnownSet() {
        MeshPeer source = new MeshPeer();
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setBaseUrl("https://b.example");
        source.setSpec(spec);

        MeshSettings settings = new MeshSettings();
        settings.setDiscoveryMaxPeers(200);
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        when(nodeIdentityService.nodeId()).thenReturn(Mono.just("local"));
        when(peerHttpClient.getAnonymous(any(), eq("/peers"), any(ParameterizedTypeReference.class)))
            .thenReturn(Mono.just(List.of(
                PeerCardDto.builder().nodeId("c-node").baseUrl("https://c.example").siteName("C")
                    .protocolVersion("1").build(),
                PeerCardDto.builder().nodeId("c-node").baseUrl("https://c.example").siteName("C-dup")
                    .protocolVersion("1").build()
            )));
        when(ssrfGuard.normalizeAndValidate(eq("https://c.example"), anyBoolean()))
            .thenReturn(java.net.URI.create("https://c.example"));
        when(client.create(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        var known = java.util.concurrent.ConcurrentHashMap.<String>newKeySet();
        StepVerifier.create(service.discoverFrom(source, known))
            .expectNext(1)
            .verifyComplete();

        verify(client).create(any(MeshPeer.class));
        assertEquals(1, known.size());
    }
}
