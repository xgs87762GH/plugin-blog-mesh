package com.gordon.blogmesh.service;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.dto.PageResult;
import com.gordon.blogmesh.dto.PostCardDto;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.extension.RemotePostCard;
import com.gordon.blogmesh.support.MeshNames;
import com.gordon.blogmesh.support.MeshQueries;
import java.net.URI;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@Service
@RequiredArgsConstructor
public class PostSyncService {

    private static final ParameterizedTypeReference<PageResult<PostCardDto>> PAGE_TYPE =
        new ParameterizedTypeReference<>() {};

    private final PeerHttpClient peerHttpClient;
    private final ReactiveExtensionClient client;

    public Mono<Void> syncPeer(MeshPeer peer) {
        if (peer == null || peer.getSpec() == null || !StringUtils.hasText(peer.getSpec().getBaseUrl())) {
            return Mono.empty();
        }
        URI base = URI.create(peer.getSpec().getBaseUrl());
        String peerNodeId = peer.getSpec().getNodeId();
        String displayName = peer.getSpec().getDisplayName();
        return fetchAllPosts(base)
            .flatMap(cards -> upsertCards(peerNodeId, displayName, cards)
                .then(markMissingStale(peerNodeId, cards))
                .then(touchConnection(peer.getMetadata().getName())));
    }

    Mono<List<PostCardDto>> fetchAllPosts(URI base) {
        return fetchPage(base, 1)
            .expand(page -> {
                if (page.getItems() == null || page.getItems().isEmpty()) {
                    return Mono.empty();
                }
                long seen = (long) page.getPage() * page.getSize();
                if (seen >= page.getTotal() || page.getItems().size() < page.getSize()) {
                    return Mono.empty();
                }
                return fetchPage(base, page.getPage() + 1);
            })
            .flatMapIterable(page -> page.getItems() == null ? List.of() : page.getItems())
            .collectList();
    }

    private Mono<PageResult<PostCardDto>> fetchPage(URI base, int page) {
        return peerHttpClient.getAnonymous(base,
                MeshConstants.PATH_POSTS + "?page=" + page + "&size=50", PAGE_TYPE)
            .defaultIfEmpty(PageResult.of(List.of(), page, 50));
    }

    private Mono<Void> upsertCards(String peerNodeId, String displayName, List<PostCardDto> cards) {
        return Flux.fromIterable(cards)
            .filter(card -> StringUtils.hasText(card.getPermalink()))
            .concatMap(card -> upsertCard(peerNodeId, displayName, card))
            .then();
    }

    private Mono<RemotePostCard> upsertCard(String peerNodeId, String displayName, PostCardDto card) {
        String name = MeshNames.cardName(peerNodeId, card.getPermalink());
        return client.fetch(RemotePostCard.class, name)
            .flatMap(existing -> {
                fillCard(existing, peerNodeId, displayName, card);
                return client.update(existing);
            })
            .switchIfEmpty(Mono.defer(() -> {
                RemotePostCard created = new RemotePostCard();
                Metadata metadata = new Metadata();
                metadata.setName(name);
                created.setMetadata(metadata);
                fillCard(created, peerNodeId, displayName, card);
                return client.create(created);
            }));
    }

    private void fillCard(RemotePostCard target, String peerNodeId, String displayName, PostCardDto card) {
        RemotePostCard.Spec spec = target.getSpec() == null ? new RemotePostCard.Spec() : target.getSpec();
        spec.setPeerNodeId(peerNodeId);
        spec.setPeerDisplayName(displayName);
        spec.setTitle(card.getTitle());
        spec.setSummary(card.getSummary());
        spec.setCover(card.getCover());
        spec.setPermalink(card.getPermalink());
        spec.setPublishedAt(card.getPublishedAt());
        spec.setUpdatedAt(card.getUpdatedAt());
        spec.setLicense(card.getLicense());
        spec.setVisitCount(card.getVisitCount());
        spec.setUpvoteCount(card.getUpvoteCount());
        spec.setCommentCount(card.getCommentCount());
        spec.setStale(false);
        target.setSpec(spec);
    }

    private Mono<Void> markMissingStale(String peerNodeId, List<PostCardDto> cards) {
        Set<String> seen = new HashSet<>();
        for (PostCardDto card : cards) {
            if (StringUtils.hasText(card.getPermalink())) {
                seen.add(card.getPermalink());
            }
        }
        return client.listAll(RemotePostCard.class, MeshQueries.peerNodeId(peerNodeId), Sort.unsorted())
            .filter(card -> card.getSpec() != null
                && !seen.contains(card.getSpec().getPermalink()))
            .flatMap(card -> {
                card.getSpec().setStale(true);
                return client.update(card);
            })
            .then();
    }

    private Mono<Void> touchConnection(String peerName) {
        return client.fetch(MeshConnection.class, peerName)
            .flatMap(conn -> {
                if (conn.getSpec() == null) {
                    conn.setSpec(new MeshConnection.Spec());
                }
                conn.getSpec().setLastSyncAt(Instant.now());
                return client.update(conn);
            })
            .then();
    }
}
