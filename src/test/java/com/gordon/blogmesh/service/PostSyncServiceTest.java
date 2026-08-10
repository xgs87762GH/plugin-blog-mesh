package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.dto.PageResult;
import com.gordon.blogmesh.dto.PostCardDto;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.extension.RemotePostCard;
import com.gordon.blogmesh.support.MeshNames;
import java.time.Instant;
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
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class PostSyncServiceTest {

    @Mock
    PeerHttpClient peerHttpClient;
    @Mock
    ReactiveExtensionClient client;

    PostSyncService service;

    @BeforeEach
    void setUp() {
        service = new PostSyncService(peerHttpClient, client);
    }

    @Test
    void upsertsCardsAndMarksMissingStale() {
        MeshPeer peer = new MeshPeer();
        Metadata meta = new Metadata();
        meta.setName("peer-abc");
        peer.setMetadata(meta);
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setBaseUrl("https://peer.example");
        spec.setNodeId("remote-1");
        spec.setDisplayName("Peer");
        peer.setSpec(spec);

        when(peerHttpClient.getAnonymous(any(), any(), any(ParameterizedTypeReference.class)))
            .thenReturn(Mono.just(PageResult.of(List.of(
                PostCardDto.builder()
                    .title("Keep")
                    .permalink("https://peer.example/p/1")
                    .publishedAt(Instant.parse("2026-01-01T00:00:00Z"))
                    .visitCount(12)
                    .upvoteCount(4)
                    .commentCount(1)
                    .license("CC BY 4.0")
                    .build()
            ), 1, 50)));

        when(client.fetch(eq(RemotePostCard.class), any())).thenReturn(Mono.empty());
        when(client.create(any(RemotePostCard.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        RemotePostCard staleCard = new RemotePostCard();
        Metadata staleMeta = new Metadata();
        staleMeta.setName("old");
        staleCard.setMetadata(staleMeta);
        RemotePostCard.Spec staleSpec = new RemotePostCard.Spec();
        staleSpec.setPeerNodeId("remote-1");
        staleSpec.setPermalink("https://peer.example/p/gone");
        staleSpec.setStale(false);
        staleCard.setSpec(staleSpec);
        when(client.listAll(eq(RemotePostCard.class), any(ListOptions.class), any()))
            .thenReturn(Flux.just(staleCard));
        when(client.update(any(RemotePostCard.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(client.fetch(eq(MeshConnection.class), eq("peer-abc"))).thenReturn(Mono.empty());

        StepVerifier.create(service.syncPeer(peer)).verifyComplete();

        ArgumentCaptor<RemotePostCard> createCaptor = ArgumentCaptor.forClass(RemotePostCard.class);
        verify(client).create(createCaptor.capture());
        assertEquals("Keep", createCaptor.getValue().getSpec().getTitle());
        assertEquals(Integer.valueOf(12), createCaptor.getValue().getSpec().getVisitCount());
        assertEquals(Integer.valueOf(4), createCaptor.getValue().getSpec().getUpvoteCount());
        assertEquals(Integer.valueOf(1), createCaptor.getValue().getSpec().getCommentCount());
        assertEquals("CC BY 4.0", createCaptor.getValue().getSpec().getLicense());
        assertEquals(MeshNames.cardName("remote-1", "https://peer.example/p/1"),
            createCaptor.getValue().getMetadata().getName());

        ArgumentCaptor<RemotePostCard> updateCaptor = ArgumentCaptor.forClass(RemotePostCard.class);
        verify(client).update(updateCaptor.capture());
        assertTrue(Boolean.TRUE.equals(updateCaptor.getValue().getSpec().getStale()));
    }
}
