package com.gordon.blogmesh.service;

import com.gordon.blogmesh.extension.InboundConnection;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.support.MeshQueries;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Console-facing peer / connection / inbound queries (keeps ExtensionClient out of endpoints).
 */
@Service
@RequiredArgsConstructor
public class MeshPeerQueryService {

    private final ReactiveExtensionClient client;

    public Mono<List<MeshPeer>> listPeers() {
        return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted()).collectList();
    }

    public Mono<List<InboundConnection>> listInbounds() {
        return client.listAll(InboundConnection.class, MeshQueries.all(), Sort.unsorted()).collectList();
    }

    public Mono<MeshPeer> requirePeer(String name) {
        return client.fetch(MeshPeer.class, name)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)));
    }

    public Mono<MeshConnection> patchDisplayEnabled(String name, Boolean displayEnabled) {
        return client.fetch(MeshConnection.class, name)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
            .flatMap(conn -> {
                if (conn.getSpec() == null) {
                    conn.setSpec(new MeshConnection.Spec());
                }
                if (displayEnabled != null) {
                    conn.getSpec().setDisplayEnabled(displayEnabled);
                }
                return client.update(conn);
            });
    }
}
