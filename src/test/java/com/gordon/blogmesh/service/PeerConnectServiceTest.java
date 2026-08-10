package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.dto.HealthInfo;
import com.gordon.blogmesh.dto.NodeInfo;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import java.net.URI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class PeerConnectServiceTest {

    @Mock
    SsrfGuard ssrfGuard;
    @Mock
    PeerHttpClient peerHttpClient;
    @Mock
    NodeIdentityService nodeIdentityService;
    @Mock
    ReactiveExtensionClient client;
    @Mock
    PluginSettingsService settingsService;
    @Mock
    MeshSyncOrchestrator meshSyncOrchestrator;
    @Mock
    PeerPurgeService peerPurgeService;
    @Mock
    PeerModerationService peerModerationService;
    @Mock
    ConnectionQuotaService connectionQuotaService;
    @Mock
    PeerDedupService peerDedupService;
    @Mock
    PeerGravestoneService peerGravestoneService;

    PeerConnectService service;

    @BeforeEach
    void setUp() {
        service = new PeerConnectService(ssrfGuard, peerHttpClient, nodeIdentityService, client,
            meshSyncOrchestrator, settingsService, peerPurgeService, peerModerationService,
            connectionQuotaService, peerDedupService, peerGravestoneService);
    }

    @Test
    void rejectsIncompatibleProtocol() {
        when(settingsService.basic()).thenReturn(Mono.just(new MeshSettings()));
        when(ssrfGuard.normalizeAndValidate(eq("https://peer.example"), anyBoolean()))
            .thenReturn(URI.create("https://peer.example"));
        when(peerHttpClient.getAnonymous(any(), eq("/node"), eq(NodeInfo.class)))
            .thenReturn(Mono.just(NodeInfo.builder()
                .nodeId("remote-1")
                .protocolVersion("999")
                .agreementAccepted(true)
                .meshEnabled(true)
                .build()));
        when(peerHttpClient.getAnonymous(any(), eq("/health"), eq(HealthInfo.class)))
            .thenReturn(Mono.just(HealthInfo.builder().status("UP").protocolVersion("999").build()));
        when(nodeIdentityService.nodeId()).thenReturn(Mono.just("local-1"));
        when(nodeIdentityService.buildNodeInfo()).thenReturn(Mono.just(NodeInfo.builder()
            .nodeId("local-1")
            .baseUrl("https://local.example")
            .build()));

        StepVerifier.create(service.connect("https://peer.example"))
            .expectErrorSatisfies(err -> {
                ResponseStatusException ex = (ResponseStatusException) err;
                assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
            })
            .verify();
        verify(client, never()).create(any());
    }

    @Test
    void createsPeerAndConnectionWhenCompatible() {
        when(settingsService.basic()).thenReturn(Mono.just(new MeshSettings()));
        when(ssrfGuard.normalizeAndValidate(eq("https://peer.example"), anyBoolean()))
            .thenReturn(URI.create("https://peer.example"));
        NodeInfo remote = NodeInfo.builder()
            .nodeId("remote-1")
            .siteName("Peer")
            .protocolVersion("1")
            .agreementAccepted(true)
            .meshEnabled(true)
            .build();
        when(peerHttpClient.getAnonymous(any(), eq("/node"), eq(NodeInfo.class)))
            .thenReturn(Mono.just(remote));
        when(peerHttpClient.getAnonymous(any(), eq("/health"), eq(HealthInfo.class)))
            .thenReturn(Mono.just(HealthInfo.builder().status("UP").protocolVersion("1").build()));
        when(nodeIdentityService.nodeId()).thenReturn(Mono.just("local-1"));
        when(nodeIdentityService.buildNodeInfo()).thenReturn(Mono.just(NodeInfo.builder()
            .nodeId("local-1")
            .baseUrl("https://local.example")
            .siteName("Local")
            .protocolVersion("1")
            .build()));
        when(client.fetch(eq(MeshPeer.class), any())).thenReturn(Mono.empty());
        when(client.create(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(client.create(any(MeshConnection.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        // acknowledgeInbound: post ok, then fetch connection and mark ack
        when(peerHttpClient.postAnonymous(any(), eq("/connections"), any())).thenReturn(Mono.empty());
        when(client.fetch(eq(MeshConnection.class), any()))
            .thenReturn(Mono.empty()) // upsertConnection switchIfEmpty create
            .thenAnswer(inv -> {
                MeshConnection conn = new MeshConnection();
                Metadata metadata = new Metadata();
                metadata.setName(inv.getArgument(1));
                conn.setMetadata(metadata);
                MeshConnection.Spec s = new MeshConnection.Spec();
                s.setPeerNodeId("remote-1");
                s.setInboundAck(false);
                conn.setSpec(s);
                return Mono.just(conn);
            });
        when(client.update(any(MeshConnection.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(meshSyncOrchestrator.syncPeerWithGossip(any())).thenReturn(Mono.empty());
        when(peerModerationService.rejectIfBlocked(any())).thenReturn(Mono.empty());
        when(connectionQuotaService.requireAvailableSlot(any(), any())).thenReturn(Mono.empty());
        when(peerDedupService.purgeDuplicatesOf(any(), any(), any())).thenReturn(Mono.empty());
        when(peerGravestoneService.clear(any(), any())).thenReturn(Mono.empty());

        StepVerifier.create(service.connect("https://peer.example"))
            .assertNext(conn -> {
                assertEquals("remote-1", conn.getSpec().getPeerNodeId());
                assertEquals(true, conn.getSpec().getDisplayEnabled());
            })
            .verifyComplete();

        ArgumentCaptor<MeshPeer> peerCaptor = ArgumentCaptor.forClass(MeshPeer.class);
        verify(client).create(peerCaptor.capture());
        assertEquals("connected", peerCaptor.getValue().getSpec().getStatus());
        assertEquals("manual", peerCaptor.getValue().getSpec().getSource());
    }
}
