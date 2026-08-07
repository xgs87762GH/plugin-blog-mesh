package com.gordon.blogmesh.service;

import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.extension.RemotePostCard;
import com.gordon.blogmesh.support.MeshQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Cascade delete helpers: cards / connection / full peer purge / soft disconnect.
 */
@Service
@RequiredArgsConstructor
public class PeerPurgeService {

    private final ReactiveExtensionClient client;

    public Mono<Void> deleteCardsByPeerNodeId(String nodeId) {
        if (!StringUtils.hasText(nodeId)) {
            return Mono.empty();
        }
        return client.listAll(RemotePostCard.class, MeshQueries.peerNodeId(nodeId), Sort.unsorted())
            .flatMap(client::delete)
            .then();
    }

    public Mono<Void> deleteConnection(String peerName) {
        if (!StringUtils.hasText(peerName)) {
            return Mono.empty();
        }
        return client.fetch(MeshConnection.class, peerName)
            .flatMap(client::delete)
            .then()
            .onErrorResume(err -> Mono.empty());
    }

    /**
     * Soft disconnect: drop cards + connection, keep peer as discovered.
     */
    public Mono<Void> softDisconnect(MeshPeer peer) {
        if (peer == null || peer.getMetadata() == null || !StringUtils.hasText(peer.getMetadata().getName())) {
            return Mono.empty();
        }
        String peerName = peer.getMetadata().getName();
        String nodeId = peer.getSpec() == null ? null : peer.getSpec().getNodeId();
        if (peer.getSpec() != null) {
            peer.getSpec().setStatus(PeerStatus.DISCOVERED.value());
        }
        return deleteCardsByPeerNodeId(nodeId)
            .then(client.update(peer))
            .then(deleteConnection(peerName))
            .then();
    }

    public Mono<Void> softDisconnectByName(String peerName) {
        if (!StringUtils.hasText(peerName)) {
            return Mono.empty();
        }
        return client.fetch(MeshPeer.class, peerName)
            .flatMap(this::softDisconnect)
            .then();
    }

    /** Hard delete: peer + cards + connection. */
    public Mono<Void> purge(MeshPeer peer) {
        if (peer == null || peer.getMetadata() == null || !StringUtils.hasText(peer.getMetadata().getName())) {
            return Mono.empty();
        }
        String peerName = peer.getMetadata().getName();
        String nodeId = peer.getSpec() == null ? null : peer.getSpec().getNodeId();
        return deleteCardsByPeerNodeId(nodeId)
            .then(deleteConnection(peerName))
            .then(client.delete(peer).then())
            .then();
    }

    public Mono<Void> purgeByName(String peerName) {
        if (!StringUtils.hasText(peerName)) {
            return Mono.empty();
        }
        return client.fetch(MeshPeer.class, peerName)
            .flatMap(this::purge)
            .then();
    }
}
