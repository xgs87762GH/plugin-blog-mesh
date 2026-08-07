package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.RemotePostCard;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class RemotePostQueryServiceTest {

    @Mock
    ReactiveExtensionClient client;

    RemotePostQueryService service;

    @BeforeEach
    void setUp() {
        service = new RemotePostQueryService(client);
    }

    @Test
    void listVisibleForThemeFiltersByDisplayEnabledAndStale() {
        MeshConnection enabled = connection("a", "node-a", true);
        RemotePostCard keep = card("node-a", "https://a.example/1", false,
            Instant.parse("2026-02-01T00:00:00Z"));
        RemotePostCard stale = card("node-a", "https://a.example/old", true,
            Instant.parse("2026-01-01T00:00:00Z"));
        RemotePostCard hiddenPeer = card("node-b", "https://b.example/1", false,
            Instant.parse("2026-03-01T00:00:00Z"));

        when(client.listAll(eq(MeshConnection.class), any(ListOptions.class), any(Sort.class)))
            .thenReturn(Flux.just(enabled));
        when(client.listAll(eq(RemotePostCard.class), any(ListOptions.class), any(Sort.class)))
            .thenReturn(Flux.just(keep, stale, hiddenPeer));

        StepVerifier.create(service.listVisibleForTheme())
            .assertNext(list -> {
                assertEquals(1, list.size());
                assertEquals("https://a.example/1", list.get(0).getSpec().getPermalink());
            })
            .verifyComplete();
    }

    private static MeshConnection connection(String name, String nodeId, boolean display) {
        MeshConnection conn = new MeshConnection();
        Metadata metadata = new Metadata();
        metadata.setName(name);
        conn.setMetadata(metadata);
        MeshConnection.Spec spec = new MeshConnection.Spec();
        spec.setPeerNodeId(nodeId);
        spec.setDisplayEnabled(display);
        conn.setSpec(spec);
        return conn;
    }

    private static RemotePostCard card(String nodeId, String permalink, boolean stale, Instant publishedAt) {
        RemotePostCard card = new RemotePostCard();
        Metadata metadata = new Metadata();
        metadata.setName(permalink);
        card.setMetadata(metadata);
        RemotePostCard.Spec spec = new RemotePostCard.Spec();
        spec.setPeerNodeId(nodeId);
        spec.setPermalink(permalink);
        spec.setTitle("t");
        spec.setStale(stale);
        spec.setPublishedAt(publishedAt);
        card.setSpec(spec);
        return card;
    }
}
