package com.gordon.blogmesh.service;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.support.MeshQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Connection quota: only lifecycle {@code connected} (incl. legacy degraded) counts.
 * discovered / blocked / purged do not consume slots.
 */
@Service
@RequiredArgsConstructor
public class ConnectionQuotaService {

    private final ReactiveExtensionClient client;
    private final PluginSettingsService settingsService;

    public Mono<Long> countActiveConnections() {
        return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted())
            .filter(peer -> peer.getSpec() != null
                && PeerStatus.countsTowardConnectionLimit(peer.getSpec().getStatus()))
            .count();
    }

    /**
     * @param peerName candidate peer resource name; if already active, reuse slot
     */
    public Mono<Void> requireAvailableSlot(String peerName) {
        return settingsService.basic().flatMap(settings -> requireAvailableSlot(peerName, settings));
    }

    public Mono<Void> requireAvailableSlot(String peerName, MeshSettings settings) {
        int max = settings.safeMaxConnectPeers();
        Mono<Boolean> alreadyActive = StringUtils.hasText(peerName)
            ? client.fetch(MeshPeer.class, peerName)
            .map(peer -> peer.getSpec() != null
                && PeerStatus.countsTowardConnectionLimit(peer.getSpec().getStatus()))
            .defaultIfEmpty(false)
            : Mono.just(false);
        return alreadyActive.flatMap(active -> {
            if (Boolean.TRUE.equals(active)) {
                return Mono.empty();
            }
            return countActiveConnections().flatMap(count -> {
                if (count >= max) {
                    return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Connection limit reached (" + max
                            + "). Disconnect or raise maxConnectPeers."));
                }
                return Mono.empty();
            });
        });
    }
}
