package com.gordon.blogmesh.service;

import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.extension.MeshPeer;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Block / unblock peers. Blocked peers keep the MeshPeer record, drop connection+cards,
 * do not count toward connection quota, and cannot be connected until unblocked.
 */
@Service
@RequiredArgsConstructor
public class PeerModerationService {

    private final ReactiveExtensionClient client;
    private final PeerPurgeService peerPurgeService;

    public Mono<MeshPeer> block(String peerName) {
        if (!StringUtils.hasText(peerName)) {
            return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "peer name required"));
        }
        return client.fetch(MeshPeer.class, peerName)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
            .flatMap(peer -> {
                String nodeId = peer.getSpec() == null ? null : peer.getSpec().getNodeId();
                if (peer.getSpec() != null) {
                    peer.getSpec().setStatus(PeerStatus.BLOCKED.value());
                    peer.getSpec().setLastError("blocked by admin");
                }
                return peerPurgeService.deleteCardsByPeerNodeId(nodeId)
                    .then(peerPurgeService.deleteConnection(peerName))
                    .then(client.update(peer));
            });
    }

    public Mono<MeshPeer> unblock(String peerName) {
        if (!StringUtils.hasText(peerName)) {
            return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "peer name required"));
        }
        return client.fetch(MeshPeer.class, peerName)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
            .flatMap(peer -> {
                if (peer.getSpec() == null) {
                    peer.setSpec(new MeshPeer.Spec());
                }
                if (!PeerStatus.isBlocked(peer.getSpec().getStatus())) {
                    return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Peer is not blocked"));
                }
                peer.getSpec().setStatus(PeerStatus.DISCOVERED.value());
                peer.getSpec().setLastError(null);
                return client.update(peer);
            });
    }

    public Mono<Void> rejectIfBlocked(String peerName) {
        if (!StringUtils.hasText(peerName)) {
            return Mono.empty();
        }
        return client.fetch(MeshPeer.class, peerName)
            .flatMap(peer -> {
                if (peer.getSpec() != null && PeerStatus.isBlocked(peer.getSpec().getStatus())) {
                    return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Peer is blocked"));
                }
                return Mono.empty();
            })
            .then();
    }
}
