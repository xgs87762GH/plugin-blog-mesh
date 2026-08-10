package com.gordon.blogmesh.service;

import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.dto.PeerCardDto;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.support.MeshQueries;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ReactiveExtensionClient;

@Service
@RequiredArgsConstructor
public class ConnectedPeersQueryService {

    private final ReactiveExtensionClient client;

    public Mono<List<PeerCardDto>> listConnectedPeerCards() {
        return client.listAll(MeshPeer.class, MeshQueries.peerStatus(PeerStatus.CONNECTED.value()),
                Sort.unsorted())
            .filter(peer -> peer.getSpec() != null)
            // Subhealthy outbound edges must not be advertised into Gossip.
            .filter(peer -> PeerHealthService.readFailCount(peer) <= 0)
            .map(peer -> PeerCardDto.builder()
                .nodeId(peer.getSpec().getNodeId())
                .baseUrl(peer.getSpec().getBaseUrl())
                .siteName(peer.getSpec().getDisplayName())
                .protocolVersion(peer.getSpec().getProtocolVersion())
                .build())
            .collectList();
    }
}
