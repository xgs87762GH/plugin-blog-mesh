package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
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
class PeerPurgeServiceTest {

    @Mock
    ReactiveExtensionClient client;

    PeerPurgeService service;

    @BeforeEach
    void setUp() {
        service = new PeerPurgeService(client);
    }

    @Test
    void purgeDeletesCardsConnectionAndPeer() {
        MeshPeer peer = peer("peer-a", "node-a");
        RemotePostCard drop = card("card-a", "node-a");
        MeshConnection conn = connection("peer-a");

        when(client.listAll(eq(RemotePostCard.class), any(ListOptions.class), any(Sort.class)))
            .thenReturn(Flux.just(drop));
        when(client.delete(drop)).thenReturn(Mono.just(drop));
        when(client.fetch(MeshConnection.class, "peer-a")).thenReturn(Mono.just(conn));
        when(client.delete(conn)).thenReturn(Mono.just(conn));
        when(client.delete(peer)).thenReturn(Mono.just(peer));

        StepVerifier.create(service.purge(peer)).verifyComplete();

        verify(client).delete(drop);
        verify(client).delete(conn);
        verify(client).delete(peer);
    }

    @Test
    void softDisconnectKeepsPeerAsDiscovered() {
        MeshPeer peer = peer("peer-a", "node-a");
        peer.getSpec().setStatus("connected");
        RemotePostCard drop = card("card-a", "node-a");
        MeshConnection conn = connection("peer-a");

        when(client.listAll(eq(RemotePostCard.class), any(ListOptions.class), any(Sort.class)))
            .thenReturn(Flux.just(drop));
        when(client.delete(drop)).thenReturn(Mono.just(drop));
        when(client.update(any(MeshPeer.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(client.fetch(MeshConnection.class, "peer-a")).thenReturn(Mono.just(conn));
        when(client.delete(conn)).thenReturn(Mono.just(conn));

        StepVerifier.create(service.softDisconnect(peer))
            .verifyComplete();

        assertEquals("discovered", peer.getSpec().getStatus());
        verify(client).update(peer);
        verify(client).delete(conn);
    }

    private static MeshPeer peer(String name, String nodeId) {
        MeshPeer peer = new MeshPeer();
        Metadata peerMeta = new Metadata();
        peerMeta.setName(name);
        peer.setMetadata(peerMeta);
        MeshPeer.Spec peerSpec = new MeshPeer.Spec();
        peerSpec.setNodeId(nodeId);
        peer.setSpec(peerSpec);
        return peer;
    }

    private static MeshConnection connection(String name) {
        MeshConnection conn = new MeshConnection();
        Metadata connMeta = new Metadata();
        connMeta.setName(name);
        conn.setMetadata(connMeta);
        return conn;
    }

    private static RemotePostCard card(String name, String peerNodeId) {
        RemotePostCard card = new RemotePostCard();
        Metadata metadata = new Metadata();
        metadata.setName(name);
        card.setMetadata(metadata);
        RemotePostCard.Spec spec = new RemotePostCard.Spec();
        spec.setPeerNodeId(peerNodeId);
        card.setSpec(spec);
        return card;
    }
}
