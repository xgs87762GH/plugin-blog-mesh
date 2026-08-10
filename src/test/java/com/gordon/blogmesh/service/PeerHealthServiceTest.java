package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.dto.HealthInfo;
import com.gordon.blogmesh.extension.MeshPeer;
import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class PeerHealthServiceTest {

    @Mock
    PeerHttpClient peerHttpClient;
    @Mock
    ReactiveExtensionClient client;
    @Mock
    PluginSettingsService settingsService;
    @Mock
    PeerPurgeService peerPurgeService;
    @Mock
    PeerGravestoneService peerGravestoneService;

    PeerHealthService service;

    @BeforeEach
    void setUp() {
        service = new PeerHealthService(peerHttpClient, client, settingsService, peerPurgeService,
            peerGravestoneService);
    }

    @Test
    void keepsConnectedAndBumpsFailCountBeforeThreshold() {
        MeshSettings settings = new MeshSettings();
        settings.setPeerHealthFailDeleteThreshold(3);
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        when(peerHttpClient.getAnonymous(any(), eq("/health"), eq(HealthInfo.class)))
            .thenReturn(Mono.error(new RuntimeException("timeout")));
        when(client.update(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        MeshPeer peer = peer("peer-a", "https://peer.example", "connected", 0);

        StepVerifier.create(service.probe(peer))
            .assertNext(updated -> {
                assertEquals("connected", updated.getSpec().getStatus());
                assertEquals("1", updated.getMetadata().getAnnotations()
                    .get(PeerHealthService.FAIL_COUNT_ANNO));
            })
            .verifyComplete();

        verify(peerPurgeService, never()).purge(any());
        verify(client).update(any(MeshPeer.class));
    }

    @Test
    void softDowngradesWhenFailCountReachesThreshold() {
        MeshSettings settings = new MeshSettings();
        settings.setPeerHealthFailDeleteThreshold(3);
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        when(peerHttpClient.getAnonymous(any(), eq("/health"), eq(HealthInfo.class)))
            .thenReturn(Mono.error(new RuntimeException("gone")));
        when(peerGravestoneService.remember(any(), any(), any(), any(Integer.class)))
            .thenReturn(Mono.empty());
        when(peerPurgeService.softDisconnect(any(MeshPeer.class))).thenReturn(Mono.empty());

        MeshPeer peer = peer("peer-a", "https://peer.example", "connected", 2);

        StepVerifier.create(service.probe(peer))
            .verifyComplete();

        ArgumentCaptor<MeshPeer> captor = ArgumentCaptor.forClass(MeshPeer.class);
        verify(peerGravestoneService).remember(eq("node-peer-a"), eq("https://peer.example"),
            eq("health-soft-downgrade"), any(Integer.class));
        verify(peerPurgeService).softDisconnect(captor.capture());
        assertEquals("peer-a", captor.getValue().getMetadata().getName());
        assertEquals("3", captor.getValue().getMetadata().getAnnotations()
            .get(PeerHealthService.FAIL_COUNT_ANNO));
        assertNotNull(captor.getValue().getMetadata().getAnnotations()
            .get(PeerHealthService.UNHEALTHY_SINCE_ANNO));
        verify(peerPurgeService, never()).purge(any());
        verify(client, never()).update(any());
    }

    @Test
    void purgeExpiredUnhealthyDeletesOldDiscovered() {
        MeshSettings settings = new MeshSettings();
        settings.setPeerUnhealthyRetainDays(30);
        MeshPeer stale = peer("old", "https://a.example", "discovered", 3);
        stale.getMetadata().getAnnotations().put(PeerHealthService.UNHEALTHY_SINCE_ANNO,
            Instant.now().minusSeconds(40L * 24 * 3600).toString());
        MeshPeer fresh = peer("new", "https://b.example", "discovered", 1);
        fresh.getMetadata().getAnnotations().put(PeerHealthService.UNHEALTHY_SINCE_ANNO,
            Instant.now().minusSeconds(2L * 24 * 3600).toString());

        when(client.listAll(eq(MeshPeer.class), any(), any())).thenReturn(Flux.just(stale, fresh));
        when(peerGravestoneService.remember(any(), any(), any(), any(Integer.class)))
            .thenReturn(Mono.empty());
        when(peerPurgeService.purge(any(MeshPeer.class))).thenReturn(Mono.empty());

        StepVerifier.create(service.purgeExpiredUnhealthy(settings))
            .expectNext(1)
            .verifyComplete();

        verify(peerPurgeService).purge(stale);
        verify(peerPurgeService, never()).purge(fresh);
    }

    @Test
    void clearsFailCountOnSuccessAndNormalizesLegacyDegraded() {
        when(settingsService.basic()).thenReturn(Mono.just(new MeshSettings()));
        when(peerHttpClient.getAnonymous(eq(URI.create("https://peer.example")), eq("/health"),
            eq(HealthInfo.class)))
            .thenReturn(Mono.just(HealthInfo.builder().status("UP").protocolVersion("1").build()));
        when(client.update(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        MeshPeer peer = peer("peer-a", "https://peer.example", "degraded", 2);

        StepVerifier.create(service.probe(peer))
            .assertNext(updated -> {
                assertEquals("connected", updated.getSpec().getStatus());
                assertNull(updated.getMetadata().getAnnotations()
                    .get(PeerHealthService.FAIL_COUNT_ANNO));
                assertNull(updated.getSpec().getLastError());
            })
            .verifyComplete();

        verify(peerPurgeService, never()).purge(any());
    }

    @Test
    void skipsBlockedPeers() {
        MeshPeer peer = peer("peer-a", "https://peer.example", "blocked", 0);
        StepVerifier.create(service.probe(peer, new MeshSettings()))
            .assertNext(p -> assertEquals("blocked", p.getSpec().getStatus()))
            .verifyComplete();
        verify(peerHttpClient, never()).getAnonymous(any(), any(), any(Class.class));
    }

    private static MeshPeer peer(String name, String baseUrl, String status, int failCount) {
        MeshPeer peer = new MeshPeer();
        Metadata metadata = new Metadata();
        metadata.setName(name);
        metadata.setAnnotations(new HashMap<>());
        if (failCount > 0) {
            metadata.getAnnotations().put(PeerHealthService.FAIL_COUNT_ANNO, String.valueOf(failCount));
        }
        peer.setMetadata(metadata);
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setBaseUrl(baseUrl);
        spec.setNodeId("node-" + name);
        spec.setStatus(status);
        peer.setSpec(spec);
        return peer;
    }
}
