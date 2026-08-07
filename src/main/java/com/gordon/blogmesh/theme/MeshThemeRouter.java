package com.gordon.blogmesh.theme;

import com.gordon.blogmesh.dto.PageResult;
import com.gordon.blogmesh.service.RemotePostQueryService;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class MeshThemeRouter {

    private static final int PAGE_SIZE = 20;

    private final RemotePostQueryService remotePostQueryService;

    @Bean
    RouterFunction<ServerResponse> meshThemeRouterFunction() {
        return RouterFunctions.route()
            .GET("/mesh", this::list)
            .GET("/mesh/page/{page}", this::list)
            .build();
    }

    private Mono<ServerResponse> list(ServerRequest request) {
        int page = parsePage(request);
        return remotePostQueryService.listVisibleForTheme()
            .map(posts -> PageResult.of(posts, page, PAGE_SIZE))
            .flatMap(result -> {
                Map<String, Object> model = new HashMap<>();
                model.put("title", "网格文章");
                model.put("posts", result.getItems());
                model.put("page", result.getPage());
                model.put("size", result.getSize());
                model.put("total", result.getTotal());
                model.put("totalPages", result.getSize() <= 0 ? 0
                    : (int) Math.ceil((double) result.getTotal() / result.getSize()));
                model.put("templateId", "mesh");
                return ServerResponse.ok().render("mesh", model);
            });
    }

    private static int parsePage(ServerRequest request) {
        try {
            if (request.pathVariables().containsKey("page")) {
                return Math.max(1, Integer.parseInt(request.pathVariable("page")));
            }
            return Math.max(1, Integer.parseInt(request.queryParam("page").orElse("1")));
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
