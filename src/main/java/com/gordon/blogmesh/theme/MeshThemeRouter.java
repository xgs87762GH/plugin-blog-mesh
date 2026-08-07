package com.gordon.blogmesh.theme;

import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.RemotePostCard;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;

@Component
@RequiredArgsConstructor
public class MeshThemeRouter {

    private final ReactiveExtensionClient client;

    @Bean
    RouterFunction<ServerResponse> meshThemeRouterFunction() {
        return RouterFunctions.route()
            .GET("/mesh", this::list)
            .GET("/mesh/page/{page}", this::list)
            .build();
    }

    private Mono<ServerResponse> list(ServerRequest request) {
        return loadVisibleCards()
            .flatMap(posts -> ServerResponse.ok().render("mesh", Map.of(
                "title", "网格文章",
                "posts", posts,
                "templateId", "mesh"
            )));
    }

    Mono<List<RemotePostCard>> loadVisibleCards() {
        return client.listAll(MeshConnection.class, new ListOptions(), Sort.unsorted())
            .filter(conn -> conn.getSpec() != null && Boolean.TRUE.equals(conn.getSpec().getDisplayEnabled()))
            .map(conn -> conn.getSpec().getPeerNodeId())
            .filter(Objects::nonNull)
            .collectList()
            .flatMap(enabledNodeIds -> {
                Set<String> enabled = new HashSet<>(enabledNodeIds);
                return client.listAll(RemotePostCard.class, new ListOptions(), Sort.unsorted())
                    .filter(card -> card.getSpec() != null)
                    .filter(card -> !Boolean.TRUE.equals(card.getSpec().getStale()))
                    .filter(card -> enabled.contains(card.getSpec().getPeerNodeId()))
                    .sort(Comparator.comparing(
                        card -> card.getSpec().getPublishedAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                    .collectList();
            });
    }
}
