package com.gordon.blogmesh.service;

import com.gordon.blogmesh.extension.MeshGravestone;
import com.gordon.blogmesh.support.MeshNames;
import com.gordon.blogmesh.support.MeshQueries;
import java.time.Instant;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Local-only tombstones so Gossip does not re-create peers for recently dead sites.
 */
@Service
@RequiredArgsConstructor
public class PeerGravestoneService {

    public static final int DEFAULT_RETAIN_DAYS = 90;

    private final ReactiveExtensionClient client;

    public Mono<Void> remember(String nodeId, String baseUrl, String reason, int retainDays) {
        int days = retainDays <= 0 ? DEFAULT_RETAIN_DAYS : retainDays;
        String name = MeshNames.gravestoneName(nodeId, baseUrl);
        if (!StringUtils.hasText(name)) {
            return Mono.empty();
        }
        Instant now = Instant.now();
        Instant expires = now.plusSeconds(days * 24L * 3600L);
        String normUrl = PeerDedupService.normalizeUrl(baseUrl);
        return client.fetch(MeshGravestone.class, name)
            .flatMap(existing -> {
                MeshGravestone.Spec spec = existing.getSpec() == null
                    ? new MeshGravestone.Spec() : existing.getSpec();
                if (StringUtils.hasText(nodeId)) {
                    spec.setNodeId(nodeId);
                }
                if (StringUtils.hasText(normUrl)) {
                    spec.setBaseUrl(normUrl);
                }
                if (StringUtils.hasText(reason)) {
                    spec.setReason(reason);
                }
                spec.setExpiresAt(expires);
                if (spec.getCreatedAt() == null) {
                    spec.setCreatedAt(now);
                }
                existing.setSpec(spec);
                return client.update(existing);
            })
            .switchIfEmpty(Mono.defer(() -> {
                MeshGravestone created = new MeshGravestone();
                Metadata metadata = new Metadata();
                metadata.setName(name);
                created.setMetadata(metadata);
                MeshGravestone.Spec spec = new MeshGravestone.Spec();
                spec.setNodeId(nodeId);
                spec.setBaseUrl(normUrl);
                spec.setReason(reason);
                spec.setCreatedAt(now);
                spec.setExpiresAt(expires);
                created.setSpec(spec);
                return client.create(created);
            }))
            .then();
    }

    public Mono<Boolean> isBlocked(String nodeId, String baseUrl) {
        Instant now = Instant.now();
        String normUrl = PeerDedupService.normalizeUrl(baseUrl);
        return client.listAll(MeshGravestone.class, MeshQueries.all(), Sort.unsorted())
            .filter(gs -> gs.getSpec() != null)
            .filter(gs -> {
                Instant exp = gs.getSpec().getExpiresAt();
                return exp == null || exp.isAfter(now);
            })
            .any(gs -> matches(gs, nodeId, normUrl));
    }

    public Mono<Void> clear(String nodeId, String baseUrl) {
        String name = MeshNames.gravestoneName(nodeId, baseUrl);
        String normUrl = PeerDedupService.normalizeUrl(baseUrl);
        Mono<Void> byName = StringUtils.hasText(name)
            ? client.fetch(MeshGravestone.class, name).flatMap(client::delete).then()
            : Mono.empty();
        return byName.thenMany(client.listAll(MeshGravestone.class, MeshQueries.all(), Sort.unsorted())
                .filter(gs -> matches(gs, nodeId, normUrl))
                .flatMap(client::delete))
            .then();
    }

    public Mono<Integer> purgeExpired() {
        Instant now = Instant.now();
        return client.listAll(MeshGravestone.class, MeshQueries.all(), Sort.unsorted())
            .filter(gs -> gs.getSpec() != null
                && gs.getSpec().getExpiresAt() != null
                && !gs.getSpec().getExpiresAt().isAfter(now))
            .concatMap(gs -> client.delete(gs).thenReturn(1))
            .reduce(0, Integer::sum)
            .defaultIfEmpty(0);
    }

    private static boolean matches(MeshGravestone gs, String nodeId, String normUrl) {
        if (gs.getSpec() == null) {
            return false;
        }
        if (StringUtils.hasText(nodeId) && Objects.equals(nodeId, gs.getSpec().getNodeId())) {
            return true;
        }
        return StringUtils.hasText(normUrl)
            && Objects.equals(normUrl, PeerDedupService.normalizeUrl(gs.getSpec().getBaseUrl()));
    }
}
