package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.extension.MeshPeer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class ConnectionQuotaServiceTest {

    @Mock
    ReactiveExtensionClient client;
    @Mock
    PluginSettingsService settingsService;

    ConnectionQuotaService service;

    @BeforeEach
    void setUp() {
        service = new ConnectionQuotaService(client, settingsService);
    }

    @Test
    void rejectsWhenAtLimitAndPeerNotYetActive() {
        MeshSettings settings = new MeshSettings();
        settings.setMaxConnectPeers(1); // limit for this test only
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        when(client.fetch(MeshPeer.class, "peer-new")).thenReturn(Mono.empty());
        when(client.listAll(eq(MeshPeer.class), any(ListOptions.class), any(Sort.class)))
            .thenReturn(Flux.just(peer("peer-old", "connected")));

        StepVerifier.create(service.requireAvailableSlot("peer-new"))
            .expectErrorSatisfies(err -> {
                ResponseStatusException ex = (ResponseStatusException) err;
                assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
            })
            .verify();
    }

    @Test
    void allowsWhenPeerAlreadyConnected() {
        MeshSettings settings = new MeshSettings();
        settings.setMaxConnectPeers(1); // limit for this test only
        when(client.fetch(MeshPeer.class, "peer-old"))
            .thenReturn(Mono.just(peer("peer-old", "connected")));

        StepVerifier.create(service.requireAvailableSlot("peer-old", settings))
            .verifyComplete();
    }

    @Test
    void countIgnoresDiscoveredAndBlocked() {
        when(client.listAll(eq(MeshPeer.class), any(ListOptions.class), any(Sort.class)))
            .thenReturn(Flux.just(
                peer("a", "connected"),
                peer("b", "discovered"),
                peer("c", "blocked"),
                peer("d", "degraded")));

        StepVerifier.create(service.countActiveConnections())
            .expectNext(2L)
            .verifyComplete();
        verify(client).listAll(eq(MeshPeer.class), any(ListOptions.class), any(Sort.class));
    }

    private static MeshPeer peer(String name, String status) {
        MeshPeer peer = new MeshPeer();
        Metadata metadata = new Metadata();
        metadata.setName(name);
        peer.setMetadata(metadata);
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setStatus(status);
        peer.setSpec(spec);
        return peer;
    }
}
