package com.gordon.blogmesh.service;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.dto.HealthInfo;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.support.MeshQueries;
import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Probe peers periodically. Failures bump fail-count while status stays connected;
 * after N consecutive failures → soft downgrade to discovered (keep MeshPeer).
 * Discovered peers marked unhealthy are hard-purged after retain days (default 30).
 */
@Service
@RequiredArgsConstructor
public class PeerHealthService {

    public static final String FAIL_COUNT_ANNO = "blogmesh.halo.run/fail-count";
    /** ISO-8601 instant when health soft-downgraded (or first fail past threshold while discovered). */
    public static final String UNHEALTHY_SINCE_ANNO = "blogmesh.halo.run/unhealthy-since";
    public static final int DEFAULT_FAIL_DELETE_THRESHOLD = 3;
    public static final int DEFAULT_UNHEALTHY_RETAIN_DAYS = 30;

    private final PeerHttpClient peerHttpClient;
    private final ReactiveExtensionClient client;
    private final PluginSettingsService settingsService;
    private final PeerPurgeService peerPurgeService;
    private final PeerGravestoneService peerGravestoneService;

    public Mono<MeshPeer> probe(MeshPeer peer) {
        return settingsService.basic().flatMap(settings -> probe(peer, settings));
    }

    public Mono<MeshPeer> probe(MeshPeer peer, MeshSettings settings) {
        if (peer == null || peer.getSpec() == null || !StringUtils.hasText(peer.getSpec().getBaseUrl())) {
            return Mono.justOrEmpty(peer);
        }
        if (PeerStatus.isBlocked(peer.getSpec().getStatus())) {
            return Mono.just(peer);
        }
        URI base = URI.create(peer.getSpec().getBaseUrl());
        return peerHttpClient.getAnonymous(base, MeshConstants.PATH_HEALTH, HealthInfo.class)
            .flatMap(health -> onSuccess(peer, health))
            .onErrorResume(err -> onFailure(peer, err.getMessage(), settings));
    }

    /** Hard-delete discovered peers whose unhealthy-since is older than retain days. */
    public Mono<Integer> purgeExpiredUnhealthy(MeshSettings settings) {
        int days = settings == null
            ? DEFAULT_UNHEALTHY_RETAIN_DAYS
            : settings.safePeerUnhealthyRetainDays();
        if (days <= 0) {
            return Mono.just(0);
        }
        Instant cutoff = Instant.now().minusSeconds(days * 24L * 3600L);
        int gsDays = settings.safePeerGravestoneRetainDays();
        return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted())
            .filter(peer -> peer.getSpec() != null && PeerStatus.isDiscovered(peer.getSpec().getStatus()))
            .filter(peer -> {
                Instant since = readUnhealthySince(peer);
                return since != null && since.isBefore(cutoff);
            })
            .concatMap(peer -> peerGravestoneService
                .remember(peer.getSpec().getNodeId(), peer.getSpec().getBaseUrl(),
                    "unhealthy-retain-expired", gsDays)
                .then(peerPurgeService.purge(peer))
                .thenReturn(1))
            .reduce(0, Integer::sum)
            .defaultIfEmpty(0);
    }

    private Mono<MeshPeer> onSuccess(MeshPeer peer, HealthInfo health) {
        if ("DOWN".equalsIgnoreCase(health.getStatus())) {
            return settingsService.basic()
                .flatMap(settings -> onFailure(peer, "peer reported DOWN", settings));
        }
        MeshPeer.Spec spec = peer.getSpec();
        spec.setLastHealthAt(Instant.now());
        spec.setLastError(null);
        if (PeerStatus.countsTowardConnectionLimit(spec.getStatus())) {
            spec.setStatus(PeerStatus.CONNECTED.value());
        }
        clearFailCount(peer);
        clearUnhealthySince(peer);
        return client.update(peer);
    }

    private Mono<MeshPeer> onFailure(MeshPeer peer, String message, MeshSettings settings) {
        int threshold = settings == null
            ? DEFAULT_FAIL_DELETE_THRESHOLD
            : settings.safePeerHealthFailDeleteThreshold();
        MeshPeer.Spec spec = peer.getSpec();
        spec.setLastError(message);
        int fails = readFailCount(peer) + 1;
        writeFailCount(peer, fails);
        if (fails >= threshold) {
            markUnhealthySinceIfAbsent(peer, Instant.now());
            String nodeId = spec.getNodeId();
            String baseUrl = spec.getBaseUrl();
            int gsDays = settings == null ? PeerGravestoneService.DEFAULT_RETAIN_DAYS
                : settings.safePeerGravestoneRetainDays();
            // Soft downgrade + local gravestone (Gossip will not re-add until expiry).
            return peerGravestoneService.remember(nodeId, baseUrl, "health-soft-downgrade", gsDays)
                .then(peerPurgeService.softDisconnect(peer))
                .then(Mono.empty());
        }
        if (PeerStatus.countsTowardConnectionLimit(spec.getStatus())) {
            spec.setStatus(PeerStatus.CONNECTED.value());
        }
        return client.update(peer);
    }

    public static int readFailCount(MeshPeer peer) {
        if (peer == null || peer.getMetadata() == null) {
            return 0;
        }
        Map<String, String> ann = peer.getMetadata().getAnnotations();
        if (ann == null || !ann.containsKey(FAIL_COUNT_ANNO)) {
            return 0;
        }
        try {
            return Integer.parseInt(ann.get(FAIL_COUNT_ANNO));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static Instant readUnhealthySince(MeshPeer peer) {
        if (peer == null || peer.getMetadata() == null) {
            return null;
        }
        Map<String, String> ann = peer.getMetadata().getAnnotations();
        if (ann == null) {
            return null;
        }
        String raw = ann.get(UNHEALTHY_SINCE_ANNO);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return Instant.parse(raw);
        } catch (Exception e) {
            return null;
        }
    }

    private void writeFailCount(MeshPeer peer, int count) {
        annotations(peer).put(FAIL_COUNT_ANNO, String.valueOf(count));
    }

    private void clearFailCount(MeshPeer peer) {
        Map<String, String> ann = peer.getMetadata() == null ? null : peer.getMetadata().getAnnotations();
        if (ann != null) {
            ann.remove(FAIL_COUNT_ANNO);
        }
    }

    private void markUnhealthySinceIfAbsent(MeshPeer peer, Instant when) {
        Map<String, String> ann = annotations(peer);
        if (!ann.containsKey(UNHEALTHY_SINCE_ANNO)) {
            ann.put(UNHEALTHY_SINCE_ANNO, when.toString());
        }
    }

    private void clearUnhealthySince(MeshPeer peer) {
        Map<String, String> ann = peer.getMetadata() == null ? null : peer.getMetadata().getAnnotations();
        if (ann != null) {
            ann.remove(UNHEALTHY_SINCE_ANNO);
        }
    }

    private static Map<String, String> annotations(MeshPeer peer) {
        Map<String, String> ann = peer.getMetadata().getAnnotations();
        if (ann == null) {
            ann = new HashMap<>();
            peer.getMetadata().setAnnotations(ann);
        }
        return ann;
    }
}
