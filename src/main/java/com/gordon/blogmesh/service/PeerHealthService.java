package com.gordon.blogmesh.service;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.dto.HealthInfo;
import com.gordon.blogmesh.extension.MeshPeer;
import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Probe peers periodically. Failures bump fail-count while status stays connected;
 * after N consecutive failures → hard delete peer + cascade articles.
 */
@Service
@RequiredArgsConstructor
public class PeerHealthService {

    public static final String FAIL_COUNT_ANNO = "blogmesh.halo.run/fail-count";
    public static final int DEFAULT_FAIL_DELETE_THRESHOLD = 3;

    private final PeerHttpClient peerHttpClient;
    private final ReactiveExtensionClient client;
    private final PluginSettingsService settingsService;
    private final PeerPurgeService peerPurgeService;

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
            return peerPurgeService.purge(peer).then(Mono.empty());
        }
        // Keep lifecycle status; only connected peers stay connected (legacy degraded → connected)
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

    private void writeFailCount(MeshPeer peer, int count) {
        Map<String, String> ann = peer.getMetadata().getAnnotations();
        if (ann == null) {
            ann = new HashMap<>();
            peer.getMetadata().setAnnotations(ann);
        }
        ann.put(FAIL_COUNT_ANNO, String.valueOf(count));
    }

    private void clearFailCount(MeshPeer peer) {
        Map<String, String> ann = peer.getMetadata().getAnnotations();
        if (ann != null) {
            ann.remove(FAIL_COUNT_ANNO);
        }
    }
}
