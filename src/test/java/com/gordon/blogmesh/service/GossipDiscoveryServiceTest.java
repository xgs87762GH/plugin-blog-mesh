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
import com.gordon.blogmesh.dto.NodeInfo;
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
    @Mock
    PeerGravestoneService peerGravestoneService;

    GossipDiscoveryService service;

    @BeforeEach
    void setUp() {
        service = new GossipDiscoveryService(peerHttpClient, client, settingsService, nodeIdentityService,
            ssrfGuard, peerGravestoneService);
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
        when(nodeIdentityService.buildNodeInfo()).thenReturn(Mono.just(NodeInfo.builder()
            .nodeId("local")
            .baseUrl("https://local.example")
            .build()));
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
        when(peerGravestoneService.isBlocked(any(), any())).thenReturn(Mono.just(false));
        when(client.fetch(eq(MeshPeer.class), any())).thenReturn(Mono.empty());
        when(client.create(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service.discoverFrom(source))
            .expectNext(1)
            .verifyComplete();

        ArgumentCaptor<MeshPeer> captor = ArgumentCaptor.forClass(MeshPeer.class);
        verify(client).create(captor.capture());
        assertEquals("discovered", captor.getValue().getSpec().getStatus());
        assertEquals("gossip", captor.getValue().getSpec().getSource());
        verify(client, never()).create(any(MeshConnection.class));
        verify(client).fetch(eq(MeshPeer.class), any());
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
        when(nodeIdentityService.buildNodeInfo()).thenReturn(Mono.just(NodeInfo.builder()
            .nodeId("local")
            .baseUrl("https://local.example")
            .build()));
        when(peerHttpClient.getAnonymous(any(), eq("/peers"), any(ParameterizedTypeReference.class)))
            .thenReturn(Mono.just(List.of(
                PeerCardDto.builder().nodeId("c-node").baseUrl("https://c.example").siteName("C")
                    .protocolVersion("1").build(),
                PeerCardDto.builder().nodeId("c-node").baseUrl("https://c.example").siteName("C-dup")
                    .protocolVersion("1").build()
            )));
        when(client.listAll(eq(MeshPeer.class), any(ListOptions.class), any())).thenReturn(Flux.empty());
        when(ssrfGuard.normalizeAndValidate(eq("https://c.example"), anyBoolean()))
            .thenReturn(java.net.URI.create("https://c.example"));
        when(peerGravestoneService.isBlocked(any(), any())).thenReturn(Mono.just(false));
        when(client.fetch(eq(MeshPeer.class), any())).thenReturn(Mono.empty());
        when(client.create(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        var known = java.util.concurrent.ConcurrentHashMap.<String>newKeySet();
        StepVerifier.create(service.discoverFrom(source, known))
            .expectNext(1)
            .verifyComplete();

        verify(client).create(any(MeshPeer.class));
        assertEquals(2, known.size()); // discovered nodeId + local nodeId seed
    }

    @Test
    void skipsWhenSameBaseUrlAlreadyConnectedUnderDifferentNodeId() {
        MeshPeer source = new MeshPeer();
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setBaseUrl("https://b.example");
        source.setSpec(spec);

        MeshPeer existing = new MeshPeer();
        MeshPeer.Spec existingSpec = new MeshPeer.Spec();
        existingSpec.setNodeId("real-a");
        existingSpec.setBaseUrl("http://halo-a:8090");
        existingSpec.setStatus("connected");
        existing.setSpec(existingSpec);

        MeshSettings settings = new MeshSettings();
        settings.setDiscoveryMaxPeers(200);
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        when(nodeIdentityService.buildNodeInfo()).thenReturn(Mono.just(NodeInfo.builder()
            .nodeId("local")
            .baseUrl("https://local.example")
            .build()));
        when(peerHttpClient.getAnonymous(any(), eq("/peers"), any(ParameterizedTypeReference.class)))
            .thenReturn(Mono.just(List.of(PeerCardDto.builder()
                .nodeId("spoof-a")
                .baseUrl("http://halo-a:8090")
                .siteName("A")
                .protocolVersion("1")
                .build())));
        when(client.listAll(eq(MeshPeer.class), any(ListOptions.class), any())).thenReturn(Flux.just(existing));
        when(ssrfGuard.normalizeAndValidate(eq("http://halo-a:8090"), anyBoolean()))
            .thenReturn(java.net.URI.create("http://halo-a:8090"));

        StepVerifier.create(service.discoverFrom(source))
            .expectNext(0)
            .verifyComplete();

        verify(client, never()).create(any(MeshPeer.class));
    }

    @Test
    void skipsSelfAdvertisedInPeerList() {
        MeshPeer source = new MeshPeer();
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setBaseUrl("https://b.example");
        source.setSpec(spec);

        MeshSettings settings = new MeshSettings();
        settings.setDiscoveryMaxPeers(200);
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        when(nodeIdentityService.buildNodeInfo()).thenReturn(Mono.just(NodeInfo.builder()
            .nodeId("local-node")
            .baseUrl("http://halo-a:8090")
            .build()));
        when(peerHttpClient.getAnonymous(any(), eq("/peers"), any(ParameterizedTypeReference.class)))
            .thenReturn(Mono.just(List.of(
                PeerCardDto.builder()
                    .nodeId("local-node")
                    .baseUrl("http://halo-a:8090")
                    .siteName("Me")
                    .protocolVersion("1")
                    .build(),
                PeerCardDto.builder()
                    .nodeId("other-id")
                    .baseUrl("http://halo-a:8090/")
                    .siteName("Me-as-url")
                    .protocolVersion("1")
                    .build()
            )));
        when(client.listAll(eq(MeshPeer.class), any(ListOptions.class), any())).thenReturn(Flux.empty());

        StepVerifier.create(service.discoverFrom(source))
            .expectNext(0)
            .verifyComplete();

        verify(client, never()).create(any(MeshPeer.class));
    }

    @Test
    void skipsGravestoneBlockedCards() {
        MeshPeer source = new MeshPeer();
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setBaseUrl("https://b.example");
        source.setSpec(spec);

        MeshSettings settings = new MeshSettings();
        settings.setDiscoveryMaxPeers(200);
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        when(nodeIdentityService.buildNodeInfo()).thenReturn(Mono.just(NodeInfo.builder()
            .nodeId("local")
            .baseUrl("https://local.example")
            .build()));
        when(peerHttpClient.getAnonymous(any(), eq("/peers"), any(ParameterizedTypeReference.class)))
            .thenReturn(Mono.just(List.of(PeerCardDto.builder()
                .nodeId("dead-node")
                .baseUrl("https://dead.example")
                .siteName("Dead")
                .protocolVersion("1")
                .build())));
        when(client.listAll(eq(MeshPeer.class), any(ListOptions.class), any())).thenReturn(Flux.empty());
        when(ssrfGuard.normalizeAndValidate(eq("https://dead.example"), anyBoolean()))
            .thenReturn(java.net.URI.create("https://dead.example"));
        when(peerGravestoneService.isBlocked(eq("dead-node"), eq("https://dead.example")))
            .thenReturn(Mono.just(true));

        StepVerifier.create(service.discoverFrom(source))
            .expectNext(0)
            .verifyComplete();

        verify(client, never()).create(any(MeshPeer.class));
    }
}
