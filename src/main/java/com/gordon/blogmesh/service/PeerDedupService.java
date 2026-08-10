package com.gordon.blogmesh.service;

import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.support.MeshQueries;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Ensure one logical remote site maps to one {@link MeshPeer}.
 * Prefer lifecycle: connected (incl. legacy) &gt; blocked &gt; discovered.
 */
@Service
@RequiredArgsConstructor
public class PeerDedupService {

    private final ReactiveExtensionClient client;
    private final PeerPurgeService peerPurgeService;

    public Mono<Void> reconcile() {
        return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted())
            .collectList()
            .flatMap(peers -> Flux.fromIterable(findDuplicatesToPurge(peers))
                .concatMap(peerPurgeService::purge)
                .then());
    }

    /**
     * After connect, drop other peers that represent the same site.
     */
    public Mono<Void> purgeDuplicatesOf(String keepPeerName, String nodeId, String baseUrl) {
        String normUrl = normalizeUrl(baseUrl);
        return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted())
            .filter(peer -> peer.getMetadata() != null
                && !Objects.equals(keepPeerName, peer.getMetadata().getName()))
            .filter(peer -> isSameSite(peer, nodeId, normUrl))
            .concatMap(peerPurgeService::purge)
            .then();
    }

    /** Remove MeshPeer rows that point at this node (should never be in discovery/connected). */
    public Mono<Void> purgeSelf(String localNodeId, String localBaseUrl) {
        String normUrl = normalizeUrl(localBaseUrl);
        if (!StringUtils.hasText(localNodeId) && !StringUtils.hasText(normUrl)) {
            return Mono.empty();
        }
        return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted())
            .filter(peer -> isSameSite(peer, localNodeId, normUrl))
            .concatMap(peerPurgeService::purge)
            .then();
    }

    static List<MeshPeer> findDuplicatesToPurge(List<MeshPeer> peers) {
        Map<String, List<MeshPeer>> byNodeId = new LinkedHashMap<>();
        Map<String, List<MeshPeer>> byUrl = new LinkedHashMap<>();
        for (MeshPeer peer : peers) {
            if (peer.getMetadata() == null || !StringUtils.hasText(peer.getMetadata().getName())) {
                continue;
            }
            String nodeId = peer.getSpec() == null ? null : peer.getSpec().getNodeId();
            String url = peer.getSpec() == null ? null : normalizeUrl(peer.getSpec().getBaseUrl());
            if (StringUtils.hasText(nodeId)) {
                byNodeId.computeIfAbsent("id:" + nodeId, k -> new ArrayList<>()).add(peer);
            }
            if (StringUtils.hasText(url)) {
                byUrl.computeIfAbsent("url:" + url, k -> new ArrayList<>()).add(peer);
            }
        }
        Map<String, MeshPeer> purge = new LinkedHashMap<>();
        collectPurge(byNodeId, purge);
        collectPurge(byUrl, purge);
        return new ArrayList<>(purge.values());
    }

    private static void collectPurge(Map<String, List<MeshPeer>> groups, Map<String, MeshPeer> purge) {
        for (List<MeshPeer> group : groups.values()) {
            if (group.size() < 2) {
                continue;
            }
            group.sort(Comparator.comparingInt(PeerDedupService::rank).reversed()
                .thenComparing(p -> p.getMetadata().getName(), Comparator.nullsLast(String::compareTo)));
            MeshPeer keep = group.get(0);
            for (int i = 1; i < group.size(); i++) {
                MeshPeer dup = group.get(i);
                // Don't purge the keeper if it also appears under another key
                if (!Objects.equals(keep.getMetadata().getName(), dup.getMetadata().getName())) {
                    purge.put(dup.getMetadata().getName(), dup);
                }
            }
        }
    }

    private static int rank(MeshPeer peer) {
        String status = peer.getSpec() == null ? null : peer.getSpec().getStatus();
        if (PeerStatus.countsTowardConnectionLimit(status)) {
            return 3;
        }
        if (PeerStatus.isBlocked(status)) {
            return 2;
        }
        if (PeerStatus.isDiscovered(status)) {
            return 1;
        }
        return 0;
    }

    private static boolean isSameSite(MeshPeer peer, String nodeId, String normUrl) {
        if (peer.getSpec() == null) {
            return false;
        }
        if (StringUtils.hasText(nodeId) && Objects.equals(nodeId, peer.getSpec().getNodeId())) {
            return true;
        }
        return StringUtils.hasText(normUrl)
            && Objects.equals(normUrl, normalizeUrl(peer.getSpec().getBaseUrl()));
    }

    static String normalizeUrl(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String u = raw.trim();
        while (u.endsWith("/") && u.length() > 1) {
            u = u.substring(0, u.length() - 1);
        }
        return u.toLowerCase(Locale.ROOT);
    }
}
