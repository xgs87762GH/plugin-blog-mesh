package com.gordon.blogmesh.service;

import com.gordon.blogmesh.client.PeerHttpClient;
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

@Service
@RequiredArgsConstructor
public class PeerHealthService {

    public static final String FAIL_COUNT_ANNO = "blogmesh.halo.run/fail-count";
    public static final int OFFLINE_THRESHOLD = 3;

    private final PeerHttpClient peerHttpClient;
    private final ReactiveExtensionClient client;

    public Mono<MeshPeer> probe(MeshPeer peer) {
        if (peer == null || peer.getSpec() == null || !StringUtils.hasText(peer.getSpec().getBaseUrl())) {
            return Mono.justOrEmpty(peer);
        }
        URI base = URI.create(peer.getSpec().getBaseUrl());
        return peerHttpClient.getAnonymous(base, "/health", HealthInfo.class)
            .flatMap(health -> onSuccess(peer, health))
            .onErrorResume(err -> onFailure(peer, err.getMessage()));
    }

    private Mono<MeshPeer> onSuccess(MeshPeer peer, HealthInfo health) {
        MeshPeer.Spec spec = peer.getSpec();
        spec.setLastHealthAt(Instant.now());
        spec.setLastError(null);
        String previous = spec.getStatus();
        if ("offline".equalsIgnoreCase(previous) || "degraded".equalsIgnoreCase(previous)) {
            // restore to connected if connection exists semantics handled by caller status
            if (!"discovered".equalsIgnoreCase(previous)) {
                spec.setStatus("connected");
            }
        }
        if ("DOWN".equalsIgnoreCase(health.getStatus())) {
            return onFailure(peer, "peer reported DOWN");
        }
        clearFailCount(peer);
        return client.update(peer);
    }

    private Mono<MeshPeer> onFailure(MeshPeer peer, String message) {
        MeshPeer.Spec spec = peer.getSpec();
        spec.setLastError(message);
        int fails = readFailCount(peer) + 1;
        writeFailCount(peer, fails);
        if (fails >= OFFLINE_THRESHOLD) {
            spec.setStatus("offline");
        } else if (!"discovered".equalsIgnoreCase(spec.getStatus())) {
            spec.setStatus("degraded");
        }
        return client.update(peer);
    }

    private int readFailCount(MeshPeer peer) {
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
