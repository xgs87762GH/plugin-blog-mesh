package com.gordon.blogmesh.service;

import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.dto.DiscoveryRefreshResult;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.support.MeshQueries;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Console-triggered sync: posts + gossip in one shot (scheduler does the same pairing).
 */
@Service
@RequiredArgsConstructor
public class MeshSyncOrchestrator {

    private final ReactiveExtensionClient client;
    private final PostSyncService postSyncService;
    private final GossipDiscoveryService gossipDiscoveryService;

    public Mono<Void> syncPeerWithGossip(MeshPeer peer) {
        return postSyncService.syncPeer(peer)
            .then(gossipDiscoveryService.discoverFrom(peer))
            .then();
    }

    /**
     * Run gossip against every connected peer.
     */
    public Mono<DiscoveryRefreshResult> refreshDiscovery() {
        return gossipDiscoveryService.loadKnownNodeIds().flatMap(knownNodeIds -> {
            AtomicInteger created = new AtomicInteger();
            AtomicInteger queried = new AtomicInteger();
            return client.listAll(MeshConnection.class, MeshQueries.all(), Sort.unsorted())
                .concatMap(conn -> {
                    String peerName = conn.getSpec() == null ? null : conn.getSpec().getPeerName();
                    if (!StringUtils.hasText(peerName)) {
                        peerName = conn.getMetadata().getName();
                    }
                    return client.fetch(MeshPeer.class, peerName)
                        .filter(peer -> peer.getSpec() != null
                            && PeerStatus.countsTowardConnectionLimit(peer.getSpec().getStatus()))
                        .flatMap(peer -> {
                            queried.incrementAndGet();
                            return gossipDiscoveryService.discoverFrom(peer, knownNodeIds)
                                .doOnNext(created::addAndGet);
                        });
                })
                .then(Mono.fromCallable(() -> DiscoveryRefreshResult.builder()
                    .created(created.get())
                    .queriedPeers(queried.get())
                    .build()));
        });
    }
}
