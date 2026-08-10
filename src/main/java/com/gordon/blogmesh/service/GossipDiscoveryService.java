package com.gordon.blogmesh.service;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.constant.PeerSource;
import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.dto.PeerCardDto;
import com.gordon.blogmesh.dto.NodeInfo;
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
    private final PeerGravestoneService peerGravestoneService;

    public Mono<Integer> discoverFrom(MeshPeer peer) {
        return Mono.zip(settingsService.basic(), loadKnownKeys())
            .flatMap(tuple -> discoverFrom(peer, tuple.getT2(), tuple.getT1()));
    }

    public Mono<Integer> discoverFrom(MeshPeer peer, Set<String> knownNodeIds) {
        return settingsService.basic()
            .flatMap(settings -> {
                KnownKeys keys = new KnownKeys(knownNodeIds, ConcurrentHashMap.newKeySet());
                return loadKnownBaseUrls().flatMap(urls -> {
                    keys.baseUrls.addAll(urls);
                    return discoverFrom(peer, keys, settings);
                });
            });
    }

    /**
     * @param knownKeys shared across one scheduler tick; must be concurrent-safe
     * @param settings already loaded for this tick (avoid re-fetch)
     */
    public Mono<Integer> discoverFrom(MeshPeer peer, Set<String> knownNodeIds, MeshSettings settings) {
        return loadKnownBaseUrls().flatMap(urls -> {
            KnownKeys keys = new KnownKeys(knownNodeIds, ConcurrentHashMap.newKeySet());
            keys.baseUrls.addAll(urls);
            return discoverFrom(peer, keys, settings);
        });
    }

    private Mono<Integer> discoverFrom(MeshPeer peer, KnownKeys knownKeys, MeshSettings settings) {
        if (peer == null || peer.getSpec() == null || !StringUtils.hasText(peer.getSpec().getBaseUrl())) {
            return Mono.just(0);
        }
        URI base = URI.create(peer.getSpec().getBaseUrl());
        return Mono.zip(
                nodeIdentityService.buildNodeInfo(),
                peerHttpClient.getAnonymous(base, MeshConstants.PATH_PEERS, PEERS_TYPE)
                    .defaultIfEmpty(java.util.List.of())
            )
            .flatMap(tuple -> {
                NodeInfo local = tuple.getT1();
                String localNodeId = local.getNodeId();
                String localUrl = PeerDedupService.normalizeUrl(local.getBaseUrl());
                AtomicInteger remainingSlots = new AtomicInteger(
                    Math.max(0, settings.safeDiscoveryMaxPeers() - knownKeys.nodeIds.size()));
                if (StringUtils.hasText(localNodeId)) {
                    knownKeys.nodeIds.add(localNodeId);
                }
                if (StringUtils.hasText(localUrl)) {
                    knownKeys.baseUrls.add(localUrl);
                }
                var cards = tuple.getT2();
                return Flux.fromIterable(cards)
                    .filter(card -> StringUtils.hasText(card.getNodeId()))
                    .filter(card -> !Objects.equals(localNodeId, card.getNodeId()))
                    .filter(card -> {
                        String cardUrl = PeerDedupService.normalizeUrl(card.getBaseUrl());
                        return !StringUtils.hasText(localUrl) || !Objects.equals(localUrl, cardUrl);
                    })
                    .concatMap(card -> createIfAbsent(card, remainingSlots, settings.isAllowPrivateNetwork(),
                        knownKeys))
                    .reduce(0, Integer::sum);
            });
    }

    public Mono<Set<String>> loadKnownNodeIds() {
        return loadKnownKeys().map(k -> k.nodeIds);
    }

    private Mono<KnownKeys> loadKnownKeys() {
        return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted())
            .collect(KnownKeys::new, KnownKeys::addPeer);
    }

    private Mono<Set<String>> loadKnownBaseUrls() {
        return client.listAll(MeshPeer.class, MeshQueries.all(), Sort.unsorted())
            .map(peer -> peer.getSpec() == null ? null : PeerDedupService.normalizeUrl(peer.getSpec().getBaseUrl()))
            .filter(StringUtils::hasText)
            .collect(ConcurrentHashMap::newKeySet, Set::add);
    }

    private Mono<Integer> createIfAbsent(PeerCardDto card, AtomicInteger remainingSlots,
        boolean allowPrivateNetwork, KnownKeys knownKeys) {
        String nodeId = card.getNodeId();
        if (!knownKeys.nodeIds.add(nodeId)) {
            return Mono.just(0);
        }
        if (remainingSlots.get() <= 0) {
            knownKeys.nodeIds.remove(nodeId);
            return Mono.just(0);
        }
        String baseUrl;
        try {
            baseUrl = ssrfGuard.normalizeAndValidate(card.getBaseUrl(), allowPrivateNetwork).toString();
        } catch (IllegalArgumentException e) {
            knownKeys.nodeIds.remove(nodeId);
            return Mono.just(0);
        }
        String normUrl = PeerDedupService.normalizeUrl(baseUrl);
        if (StringUtils.hasText(normUrl) && !knownKeys.baseUrls.add(normUrl)) {
            // Same site already tracked under another nodeId — do not create a second MeshPeer.
            knownKeys.nodeIds.remove(nodeId);
            return Mono.just(0);
        }
        String peerName = MeshNames.peerName(nodeId);
        return peerGravestoneService.isBlocked(nodeId, baseUrl)
            .flatMap(blocked -> {
                if (Boolean.TRUE.equals(blocked)) {
                    knownKeys.nodeIds.remove(nodeId);
                    knownKeys.baseUrls.remove(normUrl);
                    return Mono.just(0);
                }
                // Never create a second peer / never downgrade connected → discovered.
                return client.fetch(MeshPeer.class, peerName)
                    .flatMap(existing -> Mono.just(0))
                    .switchIfEmpty(Mono.defer(() -> client.create(buildDiscoveredPeer(peerName, nodeId, baseUrl, card))
                        .doOnSuccess(p -> remainingSlots.decrementAndGet())
                        .thenReturn(1)
                        .onErrorResume(err -> {
                            knownKeys.nodeIds.remove(nodeId);
                            knownKeys.baseUrls.remove(normUrl);
                            return Mono.just(0);
                        })));
            });
    }

    private static final class KnownKeys {
        final Set<String> nodeIds;
        final Set<String> baseUrls;

        KnownKeys() {
            this(ConcurrentHashMap.newKeySet(), ConcurrentHashMap.newKeySet());
        }

        KnownKeys(Set<String> nodeIds, Set<String> baseUrls) {
            this.nodeIds = nodeIds;
            this.baseUrls = baseUrls;
        }

        void addPeer(MeshPeer peer) {
            if (peer.getSpec() == null) {
                return;
            }
            if (StringUtils.hasText(peer.getSpec().getNodeId())) {
                nodeIds.add(peer.getSpec().getNodeId());
            }
            String url = PeerDedupService.normalizeUrl(peer.getSpec().getBaseUrl());
            if (StringUtils.hasText(url)) {
                baseUrls.add(url);
            }
        }
    }

    private static MeshPeer buildDiscoveredPeer(String peerName, String nodeId, String baseUrl,
        PeerCardDto card) {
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
        return created;
    }
}
