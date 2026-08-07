package com.gordon.blogmesh.endpoint;

import static org.springframework.web.reactive.function.server.RequestPredicates.accept;

import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.dto.ConnectionRegisterRequest;
import com.gordon.blogmesh.service.AgreementGate;
import com.gordon.blogmesh.service.ConnectedPeersQueryService;
import com.gordon.blogmesh.service.InboundConnectionService;
import com.gordon.blogmesh.service.LocalPostIndexService;
import com.gordon.blogmesh.service.MeshRateLimiterSupport;
import com.gordon.blogmesh.service.NodeIdentityService;
import com.gordon.blogmesh.support.ClientIpResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.endpoint.CustomEndpoint;
import run.halo.app.extension.GroupVersion;

@Component
@RequiredArgsConstructor
public class MeshAnonymousEndpoint implements CustomEndpoint {

    private final NodeIdentityService nodeIdentityService;
    private final PluginSettingsService settingsService;
    private final AgreementGate agreementGate;
    private final LocalPostIndexService localPostIndexService;
    private final ConnectedPeersQueryService connectedPeersQueryService;
    private final InboundConnectionService inboundConnectionService;
    private final MeshRateLimiterSupport rateLimiterSupport;

    @Override
    public RouterFunction<ServerResponse> endpoint() {
        return org.springdoc.webflux.core.fn.SpringdocRouteBuilder.route()
            .GET("/node", accept(MediaType.APPLICATION_JSON), this::node,
                builder -> builder.operationId("getMeshNode").tag("AnonymousBlogMesh")
                    .description("Mesh node card"))
            .GET("/health", accept(MediaType.APPLICATION_JSON), this::health,
                builder -> builder.operationId("getMeshHealth").tag("AnonymousBlogMesh")
                    .description("Mesh health probe"))
            .GET("/posts", accept(MediaType.APPLICATION_JSON), this::posts,
                builder -> builder.operationId("listMeshPosts").tag("AnonymousBlogMesh")
                    .description("Exposed post cards"))
            .GET("/peers", accept(MediaType.APPLICATION_JSON), this::peers,
                builder -> builder.operationId("listMeshPeers").tag("AnonymousBlogMesh")
                    .description("Connected peer cards for gossip"))
            .POST("/connections", accept(MediaType.APPLICATION_JSON), this::connections,
                builder -> builder.operationId("registerMeshConnection").tag("AnonymousBlogMesh")
                    .description("Register inbound connection"))
            .build();
    }

    @Override
    public GroupVersion groupVersion() {
        return new GroupVersion(MeshConstants.ANONYMOUS_API_GROUP, MeshConstants.API_VERSION);
    }

    private Mono<ServerResponse> node(ServerRequest request) {
        return rateLimited(request, false)
            .flatMap(ok -> nodeIdentityService.buildNodeInfo())
            .flatMap(info -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(info));
    }

    private Mono<ServerResponse> health(ServerRequest request) {
        return rateLimited(request, false)
            .flatMap(ok -> nodeIdentityService.buildHealthInfo())
            .flatMap(info -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(info));
    }

    private Mono<ServerResponse> posts(ServerRequest request) {
        int page = parseInt(request.queryParam("page").orElse("1"), 1);
        int size = parseInt(request.queryParam("size").orElse("20"), 20);
        return rateLimited(request, false)
            .flatMap(ok -> settingsService.basic())
            .doOnNext(agreementGate::requireMeshOpen)
            .flatMap(settings -> localPostIndexService.listExposedPosts(settings, page, size))
            .flatMap(result -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(result));
    }

    private Mono<ServerResponse> peers(ServerRequest request) {
        return rateLimited(request, false)
            .flatMap(ok -> settingsService.basic())
            .doOnNext(agreementGate::requireMeshOpen)
            .flatMap(settings -> connectedPeersQueryService.listConnectedPeerCards())
            .flatMap(list -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(list));
    }

    private Mono<ServerResponse> connections(ServerRequest request) {
        return rateLimited(request, true)
            .flatMap(ok -> settingsService.basic())
            .doOnNext(agreementGate::requireMeshOpen)
            .flatMap(settings -> request.bodyToMono(ConnectionRegisterRequest.class)
                .defaultIfEmpty(new ConnectionRegisterRequest())
                .flatMap(body -> {
                    String ua = request.headers().firstHeader("User-Agent");
                    return inboundConnectionService.upsert(body, ua);
                }))
            .flatMap(saved -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(saved));
    }

    private Mono<Boolean> rateLimited(ServerRequest request, boolean connection) {
        String ip = ClientIpResolver.resolve(request.exchange());
        boolean allowed = connection
            ? rateLimiterSupport.tryAcquireConnection(ip)
            : rateLimiterSupport.tryAcquire(ip);
        if (!allowed) {
            return Mono.error(new org.springframework.web.server.ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS, "rate limited"));
        }
        return Mono.just(true);
    }

    private static int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
