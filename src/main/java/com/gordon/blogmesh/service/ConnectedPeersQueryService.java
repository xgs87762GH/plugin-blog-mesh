package com.gordon.blogmesh.service;

import com.gordon.blogmesh.dto.PeerCardDto;
import com.gordon.blogmesh.extension.MeshPeer;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;

@Service
@RequiredArgsConstructor
public class ConnectedPeersQueryService {

    private final ReactiveExtensionClient client;

    public Mono<List<PeerCardDto>> listConnectedPeerCards() {
        return client.listAll(MeshPeer.class, new ListOptions(), Sort.unsorted())
            .filter(peer -> peer.getSpec() != null && "connected".equalsIgnoreCase(peer.getSpec().getStatus()))
            .map(peer -> PeerCardDto.builder()
                .nodeId(peer.getSpec().getNodeId())
                .baseUrl(peer.getSpec().getBaseUrl())
                .siteName(peer.getSpec().getDisplayName())
                .protocolVersion(peer.getSpec().getProtocolVersion())
                .build())
            .collectList();
    }
}
