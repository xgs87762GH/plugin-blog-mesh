package com.gordon.blogmesh.service;

import com.gordon.blogmesh.client.PeerHttpClient;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.constant.PeerSource;
import com.gordon.blogmesh.constant.PeerStatus;
import com.gordon.blogmesh.dto.ConnectionRegisterRequest;
import com.gordon.blogmesh.dto.HealthInfo;
import com.gordon.blogmesh.dto.NodeInfo;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.support.MeshNames;
import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@Service
@RequiredArgsConstructor
public class PeerConnectService {

    private final SsrfGuard ssrfGuard;
    private final PeerHttpClient peerHttpClient;
    private final NodeIdentityService nodeIdentityService;
    private final ReactiveExtensionClient client;
    private final MeshSyncOrchestrator meshSyncOrchestrator;
    private final PluginSettingsService settingsService;
    private final PeerPurgeService peerPurgeService;
    private final PeerModerationService peerModerationService;
    private final ConnectionQuotaService connectionQuotaService;
    private final PeerDedupService peerDedupService;
    private final PeerGravestoneService peerGravestoneService;

    public Mono<MeshConnection> connect(String rawBaseUrl) {
        return settingsService.basic().flatMap(settings -> {
            final URI base;
            try {
                base = ssrfGuard.normalizeAndValidate(rawBaseUrl, settings.isAllowPrivateNetwork());
            } catch (IllegalArgumentException e) {
                return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage()));
            }
            return doConnect(base, settings);
        });
    }

    private Mono<MeshConnection> doConnect(URI base, com.gordon.blogmesh.config.MeshSettings settings) {
        return Mono.zip(
                peerHttpClient.getAnonymous(base, MeshConstants.PATH_NODE, NodeInfo.class),
                peerHttpClient.getAnonymous(base, MeshConstants.PATH_HEALTH, HealthInfo.class),
                nodeIdentityService.nodeId(),
                nodeIdentityService.buildNodeInfo()
            )
            .flatMap(tuple -> {
                NodeInfo remote = tuple.getT1();
                HealthInfo health = tuple.getT2();
                String localNodeId = tuple.getT3();
                NodeInfo local = tuple.getT4();
                try {
                    validateRemote(remote, health, localNodeId, local.getBaseUrl(), base.toString());
                } catch (ResponseStatusException e) {
                    return Mono.error(e);
                }
                String peerName = MeshNames.peerName(remote.getNodeId());
                return peerModerationService.rejectIfBlocked(peerName)
                    .then(connectionQuotaService.requireAvailableSlot(peerName, settings))
                    .then(upsertPeer(peerName, remote, base.toString(), PeerSource.MANUAL.value()))
                    .flatMap(peer -> upsertConnection(peerName, remote.getNodeId())
                        .flatMap(conn -> acknowledgeInbound(base, local, peerName)
                            .then(peerDedupService.purgeDuplicatesOf(peerName, remote.getNodeId(),
                                base.toString()))
                            .then(peerGravestoneService.clear(remote.getNodeId(), base.toString()))
                            .then(meshSyncOrchestrator.syncPeerWithGossip(peer))
                            .thenReturn(conn)));
            });
    }

    public Mono<Void> disconnect(String peerName) {
        return peerPurgeService.softDisconnectByName(peerName);
    }

    private void validateRemote(NodeInfo remote, HealthInfo health, String localNodeId,
        String localBaseUrl, String remoteBaseUrl) {
        if (remote == null || !StringUtils.hasText(remote.getNodeId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Peer node info incomplete");
        }
        if (!MeshConstants.PROTOCOL_VERSION.equals(remote.getProtocolVersion())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Incompatible protocolVersion");
        }
        if (!remote.isAgreementAccepted() || !remote.isMeshEnabled()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Peer mesh is not open");
        }
        if (health != null && "DOWN".equalsIgnoreCase(health.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Peer health is DOWN");
        }
        if (Objects.equals(localNodeId, remote.getNodeId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot connect to self");
        }
        if (StringUtils.hasText(localBaseUrl)
            && StringUtils.hasText(remoteBaseUrl)
            && Objects.equals(stripSlash(localBaseUrl), stripSlash(remoteBaseUrl))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot connect to self");
        }
    }

    private Mono<MeshPeer> upsertPeer(String peerName, NodeInfo remote, String baseUrl, String source) {
        return client.fetch(MeshPeer.class, peerName)
            .flatMap(existing -> {
                MeshPeer.Spec spec = existing.getSpec() == null ? new MeshPeer.Spec() : existing.getSpec();
                fillPeerSpec(spec, remote, baseUrl, source, PeerStatus.CONNECTED.value());
                existing.setSpec(spec);
                return client.update(existing);
            })
            .switchIfEmpty(Mono.defer(() -> {
                MeshPeer created = new MeshPeer();
                Metadata metadata = new Metadata();
                metadata.setName(peerName);
                created.setMetadata(metadata);
                MeshPeer.Spec spec = new MeshPeer.Spec();
                fillPeerSpec(spec, remote, baseUrl, source, PeerStatus.CONNECTED.value());
                created.setSpec(spec);
                return client.create(created);
            }));
    }

    private void fillPeerSpec(MeshPeer.Spec spec, NodeInfo remote, String baseUrl, String source,
        String status) {
        spec.setBaseUrl(baseUrl);
        spec.setNodeId(remote.getNodeId());
        spec.setDisplayName(remote.getSiteName());
        spec.setStatus(status);
        if (!StringUtils.hasText(spec.getSource()) || PeerSource.MANUAL.matches(source)) {
            spec.setSource(source);
        }
        spec.setProtocolVersion(remote.getProtocolVersion());
        spec.setLastHealthAt(Instant.now());
        spec.setLastError(null);
    }

    private Mono<MeshConnection> upsertConnection(String peerName, String peerNodeId) {
        return client.fetch(MeshConnection.class, peerName)
            .flatMap(existing -> {
                MeshConnection.Spec spec = existing.getSpec() == null
                    ? new MeshConnection.Spec() : existing.getSpec();
                spec.setPeerName(peerName);
                spec.setPeerNodeId(peerNodeId);
                if (spec.getDisplayEnabled() == null) {
                    spec.setDisplayEnabled(true);
                }
                spec.setInboundAck(false);
                existing.setSpec(spec);
                return client.update(existing);
            })
            .switchIfEmpty(Mono.defer(() -> {
                MeshConnection created = new MeshConnection();
                Metadata metadata = new Metadata();
                metadata.setName(peerName);
                created.setMetadata(metadata);
                MeshConnection.Spec spec = new MeshConnection.Spec();
                spec.setPeerName(peerName);
                spec.setPeerNodeId(peerNodeId);
                spec.setDisplayEnabled(true);
                spec.setInboundAck(false);
                created.setSpec(spec);
                return client.create(created);
            }));
    }

    private Mono<Void> acknowledgeInbound(URI remoteBase, NodeInfo local, String peerName) {
        ConnectionRegisterRequest body = new ConnectionRegisterRequest();
        body.setNodeId(local.getNodeId());
        body.setBaseUrl(local.getBaseUrl());
        body.setSiteName(local.getSiteName());
        body.setPluginVersion(local.getPluginVersion());
        body.setProtocolVersion(local.getProtocolVersion());
        return peerHttpClient.postAnonymous(remoteBase, MeshConstants.PATH_CONNECTIONS, body)
            .then(client.fetch(MeshConnection.class, peerName)
                .flatMap(conn -> {
                    if (conn.getSpec() != null) {
                        conn.getSpec().setInboundAck(true);
                    }
                    return client.update(conn);
                })
                .then())
            .onErrorResume(err -> Mono.empty());
    }

    private static String stripSlash(String url) {
        if (!StringUtils.hasText(url)) {
            return "";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
