package com.gordon.blogmesh.service;

import com.gordon.blogmesh.dto.PageResult;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.RemotePostCard;
import com.gordon.blogmesh.support.MeshQueries;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

@Service
@RequiredArgsConstructor
public class RemotePostQueryService {

    private final ReactiveExtensionClient client;

    public Mono<PageResult<RemotePostCard>> listActive(int page, int size) {
        return listActiveCards()
            .map(list -> PageResult.of(list, page, size));
    }

    public Mono<Long> countActive() {
        return listActiveCards().map(list -> (long) list.size());
    }

    /**
     * Theme /mesh: non-stale cards whose peer connection has displayEnabled=true.
     */
    public Mono<List<RemotePostCard>> listVisibleForTheme() {
        return client.listAll(MeshConnection.class, MeshQueries.displayEnabled(true), Sort.unsorted())
            .map(conn -> conn.getSpec() == null ? null : conn.getSpec().getPeerNodeId())
            .filter(Objects::nonNull)
            .collectList()
            .flatMap(enabledNodeIds -> {
                Set<String> enabled = new HashSet<>(enabledNodeIds);
                return listActiveCards()
                    .map(cards -> cards.stream()
                        .filter(card -> enabled.contains(card.getSpec().getPeerNodeId()))
                        .toList());
            });
    }

    private Mono<List<RemotePostCard>> listActiveCards() {
        // stale is not indexed; filter in memory after list
        return client.listAll(RemotePostCard.class, MeshQueries.all(), Sort.unsorted())
            .filter(card -> card.getSpec() != null)
            .filter(card -> !Boolean.TRUE.equals(card.getSpec().getStale()))
            .sort(byPublishedAtDesc())
            .collectList();
    }

    static java.util.Comparator<RemotePostCard> byPublishedAtDesc() {
        return java.util.Comparator.comparing(
            (RemotePostCard card) -> card.getSpec() == null ? null : card.getSpec().getPublishedAt(),
            java.util.Comparator.nullsLast(
                java.util.Comparator.<java.time.Instant>naturalOrder().reversed()));
    }
}
