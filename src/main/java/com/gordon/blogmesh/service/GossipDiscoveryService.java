package com.gordon.blogmesh.service;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.dto.PeerCardDto;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.support.MeshNames;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@Service
@RequiredArgsConstructor
public class GossipDiscoveryService {

    private static final ParameterizedTypeReference<List<PeerCardDto>> PEERS_TYPE =
        new ParameterizedTypeReference<>() {};

    private final PeerHttpClient peerHttpClient;
    private final ReactiveExtensionClient client;
    private final PluginSettingsService settingsService;
    private final NodeIdentityService nodeIdentityService;
    private final SsrfGuard ssrfGuard;

    /**
     * Pull peer cards from a connected peer into local discovery list only (no Connection).
     *
     * @return number of newly created discovered peers
     */
    public Mono<Integer> discoverFrom(MeshPeer peer) {
        if (peer == null || peer.getSpec() == null || !StringUtils.hasText(peer.getSpec().getBaseUrl())) {
            return Mono.just(0);
        }
        URI base = URI.create(peer.getSpec().getBaseUrl());
        return Mono.zip(
                settingsService.basic(),
                nodeIdentityService.nodeId(),
                peerHttpClient.getAnonymous(base, "/peers", PEERS_TYPE).defaultIfEmpty(List.of()),
                client.listAll(MeshPeer.class, new ListOptions(), Sort.unsorted()).count()
            )
            .flatMap(tuple -> {
                MeshSettings settings = tuple.getT1();
                String localNodeId = tuple.getT2();
                List<PeerCardDto> cards = tuple.getT3();
                AtomicInteger remainingSlots =
                    new AtomicInteger(Math.max(0, settings.safeDiscoveryMaxPeers() - tuple.getT4().intValue()));
                return Flux.fromIterable(cards)
                    .filter(card -> StringUtils.hasText(card.getNodeId()))
                    .filter(card -> !Objects.equals(localNodeId, card.getNodeId()))
                    .concatMap(card -> createIfAbsent(card, remainingSlots))
                    .reduce(0, Integer::sum);
            });
    }

    private Mono<Integer> createIfAbsent(PeerCardDto card, AtomicInteger remainingSlots) {
        String peerName = MeshNames.peerName(card.getNodeId());
        return client.fetch(MeshPeer.class, peerName)
            .map(existing -> 0)
            .switchIfEmpty(Mono.defer(() -> {
                if (remainingSlots.get() <= 0) {
                    return Mono.just(0);
                }
                String baseUrl;
                try {
                    baseUrl = ssrfGuard.normalizeAndValidate(card.getBaseUrl()).toString();
                } catch (IllegalArgumentException e) {
                    return Mono.just(0);
                }
                MeshPeer created = new MeshPeer();
                Metadata metadata = new Metadata();
                metadata.setName(peerName);
                created.setMetadata(metadata);
                MeshPeer.Spec spec = new MeshPeer.Spec();
                spec.setNodeId(card.getNodeId());
                spec.setBaseUrl(baseUrl);
                spec.setDisplayName(card.getSiteName());
                spec.setStatus("discovered");
                spec.setSource("gossip");
                spec.setProtocolVersion(card.getProtocolVersion());
                spec.setLastHealthAt(Instant.now());
                created.setSpec(spec);
                return client.create(created)
                    .doOnSuccess(p -> remainingSlots.decrementAndGet())
                    .thenReturn(1);
            }));
    }
}
