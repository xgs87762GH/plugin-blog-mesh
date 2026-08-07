package com.gordon.blogmesh.endpoint;

import static org.springframework.web.reactive.function.server.RequestPredicates.accept;

import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.dto.AgreementAcceptRequest;
import com.gordon.blogmesh.dto.ConnectPeerRequest;
import com.gordon.blogmesh.dto.DisplayEnabledPatch;
import com.gordon.blogmesh.dto.MeshSettingsUpdateRequest;
import com.gordon.blogmesh.dto.NodeInfo;
import com.gordon.blogmesh.extension.InboundConnection;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.extension.RemotePostCard;
import com.gordon.blogmesh.service.NodeIdentityService;
import com.gordon.blogmesh.service.PeerConnectService;
import com.gordon.blogmesh.service.PostSyncService;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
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
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;

@Component
@RequiredArgsConstructor
public class MeshConsoleEndpoint implements CustomEndpoint {

    private final PluginSettingsService settingsService;
    private final NodeIdentityService nodeIdentityService;
    private final PeerConnectService peerConnectService;
    private final PostSyncService postSyncService;
    private final ReactiveExtensionClient client;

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
                return settings;
            }))
            .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s));
    }

    private Mono<ServerResponse> overview(ServerRequest request) {
        return nodeIdentityService.buildNodeInfo()
            .map(node -> {
                Map<String, Object> body = new HashMap<>();
                body.put("node", node);
                body.put("urls", publicUrls(node));
                return body;
            })
            .flatMap(body -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(body));
    }

    private Map<String, String> publicUrls(NodeInfo node) {
        String base = node.getBaseUrl() == null ? "" : node.getBaseUrl();
        String api = base + MeshConstants.ANONYMOUS_API_BASE_PATH;
        Map<String, String> urls = new HashMap<>();
        urls.put("node", api + "/node");
        urls.put("health", api + "/health");
        urls.put("posts", api + "/posts");
        urls.put("peers", api + "/peers");
        urls.put("connections", api + "/connections");
        urls.put("feed", base + "/mesh/feed.xml");
        return urls;
    }

    private Mono<ServerResponse> listPeers(ServerRequest request) {
        return client.listAll(MeshPeer.class, new ListOptions(), Sort.unsorted())
            .collectList()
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
        return client.fetch(MeshPeer.class, name)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
            .flatMap(postSyncService::syncPeer)
            .then(ServerResponse.ok().build());
    }

    private Mono<ServerResponse> disconnect(ServerRequest request) {
        return peerConnectService.disconnect(request.pathVariable("name"))
            .then(ServerResponse.ok().build());
    }

    private Mono<ServerResponse> patchConnection(ServerRequest request) {
        String name = request.pathVariable("name");
        return request.bodyToMono(DisplayEnabledPatch.class)
            .defaultIfEmpty(new DisplayEnabledPatch())
            .flatMap(patch -> client.fetch(MeshConnection.class, name)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .flatMap(conn -> {
                    if (conn.getSpec() == null) {
                        conn.setSpec(new MeshConnection.Spec());
                    }
                    if (patch.getDisplayEnabled() != null) {
                        conn.getSpec().setDisplayEnabled(patch.getDisplayEnabled());
                    }
                    return client.update(conn);
                }))
            .flatMap(conn -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(conn));
    }

    private Mono<ServerResponse> listInbounds(ServerRequest request) {
        return client.listAll(InboundConnection.class, new ListOptions(), Sort.unsorted())
            .collectList()
            .flatMap(list -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(list));
    }

    private Mono<ServerResponse> listRemotePosts(ServerRequest request) {
        return client.listAll(RemotePostCard.class, new ListOptions(), Sort.unsorted())
            .filter(card -> card.getSpec() == null || !Boolean.TRUE.equals(card.getSpec().getStale()))
            .collectList()
            .flatMap(list -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(list));
    }
}
