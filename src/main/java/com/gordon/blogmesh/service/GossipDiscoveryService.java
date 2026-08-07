package com.gordon.blogmesh.service;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.constant.PeerSource;
import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.dto.PeerCardDto;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.support.MeshNames;
import com.gordon.blogmesh.support.MeshQueries;
import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * Gossip discovery with O(1) in-round dedup:
 * known nodeIds live in a shared ConcurrentHashMap keySet (preloaded + claimed).
 * Duplicate cards from overlapping peer neighborhoods skip Extension fetch.
 */
@Service
@RequiredArgsConstructor
public class GossipDiscoveryService {

    private static final ParameterizedTypeReference<java.util.List<PeerCardDto>> PEERS_TYPE =
        new ParameterizedTypeReference<>() {};

    private final PeerHttpClient peerHttpClient;
    private final ReactiveExtensionClient client;
    private final PluginSettingsService settingsService;
    private final NodeIdentityService nodeIdentityService;
    private final SsrfGuard ssrfGuard;

    public Mono<Integer> discoverFrom(MeshPeer peer) {
        return Mono.zip(settingsService.basic(), loadKnownNodeIds())
            .flatMap(tuple -> discoverFrom(peer, tuple.getT2(), tuple.getT1()));
    }

    public Mono<Integer> discoverFrom(MeshPeer peer, Set<String> knownNodeIds) {
        return settingsService.basic()
            .flatMap(settings -> discoverFrom(peer, knownNodeIds, settings));
    }

    /**
     * @param knownNodeIds shared across one scheduler tick; must be concurrent-safe
     * @param settings already loaded for this tick (avoid re-fetch)
     */
    public Mono<Integer> discoverFrom(MeshPeer peer, Set<String> knownNodeIds, MeshSettings settings) {
        if (peer == null || peer.getSpec() == null || !StringUtils.hasText(peer.getSpec().getBaseUrl())) {
            return Mono.just(0);
        }
        URI base = URI.create(peer.getSpec().getBaseUrl());
        return Mono.zip(
                nodeIdentityService.nodeId(),
                peerHttpClient.getAnonymous(base, MeshConstants.PATH_PEERS, PEERS_TYPE)
                    .defaultIfEmpty(java.util.List.of()),
                Mono.fromSupplier(knownNodeIds::size)
            )
            .flatMap(tuple -> {
                String localNodeId = tuple.getT1();
                var cards = tuple.getT2();
                AtomicInteger remainingSlots = new AtomicInteger(
                    Math.max(0, settings.safeDiscoveryMaxPeers() - tuple.getT3()));
                return Flux.fromIterable(cards)
                    .filter(card -> StringUtils.hasText(card.getNodeId()))
                    .filter(card -> !Objects.equals(localNodeId, card.getNodeId()))
                    .concatMap(card -> createIfAbsent(card, remainingSlots, settings.isAllowPrivateNetwork(),
                        knownNodeIds))
                    .reduce(0, Integer::sum);
            });
    }

    public Mono<Set<String>> loadKnownNodeIds() {
        return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted())
            .map(peer -> peer.getSpec() == null ? null : peer.getSpec().getNodeId())
            .filter(StringUtils::hasText)
            .collect(ConcurrentHashMap::newKeySet, Set::add);
    }

    private Mono<Integer> createIfAbsent(PeerCardDto card, AtomicInteger remainingSlots,
        boolean allowPrivateNetwork, Set<String> knownNodeIds) {
        String nodeId = card.getNodeId();
        if (!knownNodeIds.add(nodeId)) {
            return Mono.just(0);
        }
        if (remainingSlots.get() <= 0) {
            knownNodeIds.remove(nodeId);
            return Mono.just(0);
        }
        String baseUrl;
        try {
            baseUrl = ssrfGuard.normalizeAndValidate(card.getBaseUrl(), allowPrivateNetwork).toString();
        } catch (IllegalArgumentException e) {
            knownNodeIds.remove(nodeId);
            return Mono.just(0);
        }
        String peerName = MeshNames.peerName(nodeId);
        MeshPeer created = new MeshPeer();
        Metadata metadata = new Metadata();
        metadata.setName(peerName);
        created.setMetadata(metadata);
        MeshPeer.Spec spec = new MeshPeer.Spec();
        spec.setNodeId(nodeId);
        spec.setBaseUrl(baseUrl);
        spec.setDisplayName(card.getSiteName());
        spec.setStatus(PeerStatus.DISCOVERED.value());
        spec.setSource(PeerSource.GOSSIP.value());
        spec.setProtocolVersion(card.getProtocolVersion());
        spec.setLastHealthAt(Instant.now());
        created.setSpec(spec);
        return client.create(created)
            .doOnSuccess(p -> remainingSlots.decrementAndGet())
            .thenReturn(1)
            .onErrorResume(err -> Mono.just(0));
    }
}
