package com.gordon.blogmesh.endpoint;

import static org.springframework.web.reactive.function.server.RequestPredicates.accept;

import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.dto.AgreementAcceptRequest;
import com.gordon.blogmesh.dto.ConnectPeerRequest;
import com.gordon.blogmesh.dto.DisplayEnabledPatch;
import com.gordon.blogmesh.dto.MeshSettingsUpdateRequest;
import com.gordon.blogmesh.dto.NodeInfo;
import com.gordon.blogmesh.service.ConnectionQuotaService;
import com.gordon.blogmesh.service.MeshPeerQueryService;
import com.gordon.blogmesh.service.MeshSyncOrchestrator;
import com.gordon.blogmesh.service.NodeIdentityService;
import com.gordon.blogmesh.service.PeerConnectService;
import com.gordon.blogmesh.service.PeerGravestoneService;
import com.gordon.blogmesh.service.PeerModerationService;
import com.gordon.blogmesh.service.PeerPurgeService;
import com.gordon.blogmesh.service.RemotePostQueryService;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.endpoint.CustomEndpoint;
import run.halo.app.extension.GroupVersion;

@Component
@RequiredArgsConstructor
public class MeshConsoleEndpoint implements CustomEndpoint {

    private final PluginSettingsService settingsService;
    private final NodeIdentityService nodeIdentityService;
    private final PeerConnectService peerConnectService;
    private final MeshSyncOrchestrator meshSyncOrchestrator;
    private final RemotePostQueryService remotePostQueryService;
    private final MeshPeerQueryService meshPeerQueryService;
    private final PeerModerationService peerModerationService;
    private final ConnectionQuotaService connectionQuotaService;
    private final PeerPurgeService peerPurgeService;
    private final PeerGravestoneService peerGravestoneService;

    @Override
    public RouterFunction<ServerResponse> endpoint() {
        return org.springdoc.webflux.core.fn.SpringdocRouteBuilder.route()
            .POST("/agreement/accept", accept(MediaType.APPLICATION_JSON), this::acceptAgreement,
                b -> b.operationId("acceptMeshAgreement").tag("ConsoleBlogMesh"))
            .PUT("/settings/mesh", accept(MediaType.APPLICATION_JSON), this::updateSettings,
                b -> b.operationId("updateMeshSettings").tag("ConsoleBlogMesh"))
            .GET("/overview", this::overview,
                b -> b.operationId("getMeshOverview").tag("ConsoleBlogMesh"))
            .GET("/peers", this::listPeers,
                b -> b.operationId("listMeshPeersConsole").tag("ConsoleBlogMesh"))
            .POST("/peers/connect", accept(MediaType.APPLICATION_JSON), this::connect,
                b -> b.operationId("connectMeshPeer").tag("ConsoleBlogMesh"))
            .POST("/peers/{name}/sync", this::syncPeer,
                b -> b.operationId("syncMeshPeer").tag("ConsoleBlogMesh"))
            .POST("/peers/{name}/disconnect", this::disconnect,
                b -> b.operationId("disconnectMeshPeer").tag("ConsoleBlogMesh"))
            .POST("/peers/{name}/block", this::blockPeer,
                b -> b.operationId("blockMeshPeer").tag("ConsoleBlogMesh"))
            .POST("/peers/{name}/unblock", this::unblockPeer,
                b -> b.operationId("unblockMeshPeer").tag("ConsoleBlogMesh"))
            .DELETE("/peers/{name}", this::deletePeer,
                b -> b.operationId("deleteMeshPeer").tag("ConsoleBlogMesh"))
            .POST("/discovery/refresh", this::refreshDiscovery,
                b -> b.operationId("refreshMeshDiscovery").tag("ConsoleBlogMesh"))
            .GET("/connections", this::listConnections,
                b -> b.operationId("listMeshConnections").tag("ConsoleBlogMesh"))
            .PATCH("/connections/{name}", accept(MediaType.APPLICATION_JSON), this::patchConnection,
                b -> b.operationId("patchMeshConnection").tag("ConsoleBlogMesh"))
            .GET("/inbounds", this::listInbounds,
                b -> b.operationId("listMeshInbounds").tag("ConsoleBlogMesh"))
            .GET("/remote-posts", this::listRemotePosts,
                b -> b.operationId("listRemotePostCards").tag("ConsoleBlogMesh"))
            .build();
    }

    @Override
    public GroupVersion groupVersion() {
        return new GroupVersion(MeshConstants.CONSOLE_API_GROUP, MeshConstants.API_VERSION);
    }

    private Mono<ServerResponse> acceptAgreement(ServerRequest request) {
        return request.bodyToMono(AgreementAcceptRequest.class)
            .defaultIfEmpty(new AgreementAcceptRequest())
            .flatMap(body -> settingsService.updateBasic(settings -> {
                settings.setAgreementAccepted(true);
                settings.setAcceptedAt(Instant.now());
                settings.setAgreementVersion(MeshConstants.AGREEMENT_VERSION);
                if (StringUtils.hasText(body.getLicense())) {
                    settings.setLicense(body.getLicense());
                }
                settings.setLicenseUrl(body.getLicenseUrl());
                if (StringUtils.hasText(body.getExposeMode())) {
                    settings.setExposeMode(body.getExposeMode());
                }
                settings.setMeshEnabled(true);
                return settings;
            }))
            .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s));
    }

    private Mono<ServerResponse> updateSettings(ServerRequest request) {
        return request.bodyToMono(MeshSettingsUpdateRequest.class)
            .defaultIfEmpty(new MeshSettingsUpdateRequest())
            .flatMap(body -> settingsService.updateBasic(settings -> {
                if (Boolean.TRUE.equals(body.getMeshEnabled()) && !settings.isAgreementAccepted()) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Agreement required");
                }
                if (body.getMeshEnabled() != null) {
                    settings.setMeshEnabled(body.getMeshEnabled());
                }
                if (StringUtils.hasText(body.getExposeMode())) {
                    settings.setExposeMode(body.getExposeMode());
                }
                if (body.getSyncIntervalMinutes() != null) {
                    settings.setSyncIntervalMinutes(body.getSyncIntervalMinutes());
                }
                if (body.getHealthIntervalMinutes() != null) {
                    settings.setHealthIntervalMinutes(body.getHealthIntervalMinutes());
                }
                if (body.getDiscoveryMaxPeers() != null) {
                    settings.setDiscoveryMaxPeers(body.getDiscoveryMaxPeers());
                }
                if (body.getAllowPrivateNetwork() != null) {
                    settings.setAllowPrivateNetwork(body.getAllowPrivateNetwork());
                }
                if (body.getPublicBaseUrl() != null) {
                    settings.setPublicBaseUrl(body.getPublicBaseUrl().trim());
                }
                if (body.getPeerHealthFailDeleteThreshold() != null) {
                    settings.setPeerHealthFailDeleteThreshold(body.getPeerHealthFailDeleteThreshold());
                }
                if (body.getPeerUnhealthyRetainDays() != null) {
                    settings.setPeerUnhealthyRetainDays(body.getPeerUnhealthyRetainDays());
                }
                if (body.getPeerGravestoneRetainDays() != null) {
                    settings.setPeerGravestoneRetainDays(body.getPeerGravestoneRetainDays());
                }
                if (body.getMaxConnectPeers() != null) {
                    settings.setMaxConnectPeers(body.getMaxConnectPeers());
                }
                return settings;
            }))
            .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s));
    }

    private Mono<ServerResponse> overview(ServerRequest request) {
        return Mono.zip(
                nodeIdentityService.buildNodeInfo(),
                settingsService.basic(),
                remotePostQueryService.countActive(),
                connectionQuotaService.countActiveConnections()
            )
            .map(tuple -> {
                Map<String, Object> body = new HashMap<>();
                body.put("node", tuple.getT1());
                body.put("urls", publicUrls(tuple.getT1()));
                body.put("allowPrivateNetwork", tuple.getT2().isAllowPrivateNetwork());
                body.put("discoveryMaxPeers", tuple.getT2().safeDiscoveryMaxPeers());
                body.put("peerHealthFailDeleteThreshold",
                    tuple.getT2().safePeerHealthFailDeleteThreshold());
                body.put("peerUnhealthyRetainDays", tuple.getT2().safePeerUnhealthyRetainDays());
                body.put("maxConnectPeers", tuple.getT2().safeMaxConnectPeers());
                body.put("syncIntervalMinutes", tuple.getT2().safeSyncIntervalMinutes());
                body.put("healthIntervalMinutes", tuple.getT2().safeHealthIntervalMinutes());
                body.put("activeConnectionCount", tuple.getT4());
                body.put("publicBaseUrl", tuple.getT2().getPublicBaseUrl() == null
                    ? "" : tuple.getT2().getPublicBaseUrl());
                body.put("remotePostCount", tuple.getT3());
                return body;
            })
            .flatMap(body -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(body));
    }

    private Map<String, String> publicUrls(NodeInfo node) {
        String base = node.getBaseUrl() == null ? "" : node.getBaseUrl();
        String api = base + MeshConstants.ANONYMOUS_API_BASE_PATH;
        Map<String, String> urls = new HashMap<>();
        urls.put("node", api + MeshConstants.PATH_NODE);
        urls.put("health", api + MeshConstants.PATH_HEALTH);
        urls.put("posts", api + MeshConstants.PATH_POSTS);
        urls.put("peers", api + MeshConstants.PATH_PEERS);
        urls.put("connections", api + MeshConstants.PATH_CONNECTIONS);
        urls.put("feed", base + "/mesh/feed.xml");
        return urls;
    }

    private Mono<ServerResponse> listPeers(ServerRequest request) {
        return meshPeerQueryService.listPeers()
            .flatMap(list -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(list));
    }

    private Mono<ServerResponse> connect(ServerRequest request) {
        return request.bodyToMono(ConnectPeerRequest.class)
            .defaultIfEmpty(new ConnectPeerRequest())
            .flatMap(body -> {
                if (!StringUtils.hasText(body.getBaseUrl())) {
                    return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "baseUrl required"));
                }
                return peerConnectService.connect(body.getBaseUrl());
            })
            .flatMap(conn -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(conn));
    }

    private Mono<ServerResponse> syncPeer(ServerRequest request) {
        String name = request.pathVariable("name");
        return meshPeerQueryService.requirePeer(name)
            .flatMap(meshSyncOrchestrator::syncPeerWithGossip)
            .then(ServerResponse.ok().build());
    }

    private Mono<ServerResponse> refreshDiscovery(ServerRequest request) {
        return meshSyncOrchestrator.refreshDiscovery()
            .flatMap(body -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(body));
    }

    private Mono<ServerResponse> listConnections(ServerRequest request) {
        return meshPeerQueryService.listConnections()
            .flatMap(list -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(list));
    }

    private Mono<ServerResponse> disconnect(ServerRequest request) {
        return peerConnectService.disconnect(request.pathVariable("name"))
            .then(ServerResponse.ok().build());
    }

    private Mono<ServerResponse> blockPeer(ServerRequest request) {
        return peerModerationService.block(request.pathVariable("name"))
            .flatMap(peer -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(peer));
    }

    private Mono<ServerResponse> unblockPeer(ServerRequest request) {
        return peerModerationService.unblock(request.pathVariable("name"))
            .flatMap(peer -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(peer));
    }

    private Mono<ServerResponse> deletePeer(ServerRequest request) {
        String name = request.pathVariable("name");
        return meshPeerQueryService.requirePeer(name)
            .flatMap(peer -> {
                String nodeId = peer.getSpec() == null ? null : peer.getSpec().getNodeId();
                String baseUrl = peer.getSpec() == null ? null : peer.getSpec().getBaseUrl();
                return settingsService.basic()
                    .flatMap(settings -> peerGravestoneService.remember(nodeId, baseUrl, "manual-delete",
                        settings.safePeerGravestoneRetainDays()))
                    .then(peerPurgeService.purge(peer));
            })
            .then(ServerResponse.noContent().build());
    }

    private Mono<ServerResponse> patchConnection(ServerRequest request) {
        String name = request.pathVariable("name");
        return request.bodyToMono(DisplayEnabledPatch.class)
            .defaultIfEmpty(new DisplayEnabledPatch())
            .flatMap(patch -> meshPeerQueryService.patchDisplayEnabled(name, patch.getDisplayEnabled()))
            .flatMap(conn -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(conn));
    }

    private Mono<ServerResponse> listInbounds(ServerRequest request) {
        return meshPeerQueryService.listInbounds()
            .flatMap(list -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(list));
    }

    private Mono<ServerResponse> listRemotePosts(ServerRequest request) {
        int page = parseInt(request.queryParam("page").orElse("1"), 1);
        int size = parseInt(request.queryParam("size").orElse("20"), 20);
        return remotePostQueryService.listActive(page, size)
            .flatMap(result -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(result));
    }

    private static int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
