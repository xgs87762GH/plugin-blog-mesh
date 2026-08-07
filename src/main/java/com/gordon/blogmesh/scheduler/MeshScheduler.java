package com.gordon.blogmesh.scheduler;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.service.GossipDiscoveryService;
import com.gordon.blogmesh.service.PeerHealthService;
import com.gordon.blogmesh.service.PostSyncService;
import com.gordon.blogmesh.support.MeshQueries;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import run.halo.app.extension.ReactiveExtensionClient;

@Component
@RequiredArgsConstructor
public class MeshScheduler {

    private final PluginSettingsService settingsService;
    private final ReactiveExtensionClient client;
    private final PostSyncService postSyncService;
    private final GossipDiscoveryService gossipDiscoveryService;
    private final PeerHealthService peerHealthService;

    private final AtomicReference<Disposable> syncLoop = new AtomicReference<>();
    private final AtomicReference<Disposable> healthLoop = new AtomicReference<>();

    public void start() {
        stop();
        MeshSettings settings = settingsService.basic()
            .defaultIfEmpty(new MeshSettings())
            .blockOptional(Duration.ofSeconds(10))
            .orElseGet(MeshSettings::new);
        Duration syncEvery = Duration.ofMinutes(settings.safeSyncIntervalMinutes());
        Duration healthEvery = Duration.ofMinutes(settings.safeHealthIntervalMinutes());
        syncLoop.set(Flux.interval(syncEvery, syncEvery)
            .onBackpressureDrop()
            .concatMap(tick -> runSyncAndGossip())
            .subscribeOn(Schedulers.boundedElastic())
            .subscribe(v -> {}, err -> {}));
        healthLoop.set(Flux.interval(healthEvery, healthEvery)
            .onBackpressureDrop()
            .concatMap(tick -> runHealth())
            .subscribeOn(Schedulers.boundedElastic())
            .subscribe(v -> {}, err -> {}));
    }

    public void stop() {
        Disposable s = syncLoop.getAndSet(null);
        if (s != null) {
            s.dispose();
        }
        Disposable h = healthLoop.getAndSet(null);
        if (h != null) {
            h.dispose();
        }
    }

    private Mono<Void> runSyncAndGossip() {
        return settingsService.basic().flatMap(settings -> {
            if (!settings.isAgreementAccepted() || !settings.isMeshEnabled()) {
                return Mono.empty();
            }
            return gossipDiscoveryService.loadKnownNodeIds().flatMap(knownNodeIds ->
                client.listAll(MeshConnection.class, MeshQueries.all(), Sort.unsorted())
                    .concatMap(conn -> {
                        String peerName = conn.getSpec() == null ? null : conn.getSpec().getPeerName();
                        if (peerName == null) {
                            peerName = conn.getMetadata().getName();
                        }
                        return client.fetch(MeshPeer.class, peerName)
                            .flatMap(peer -> postSyncService.syncPeer(peer)
                                .then(gossipDiscoveryService.discoverFrom(peer, knownNodeIds, settings))
                                .then());
                    })
                    .then());
        });
    }

    private Mono<Void> runHealth() {
        return settingsService.basic().flatMap(settings -> {
            if (!settings.isAgreementAccepted() || !settings.isMeshEnabled()) {
                return Mono.empty();
            }
            return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted())
                .flatMap(peer -> peerHealthService.probe(peer, settings))
                .then();
        });
    }
}
