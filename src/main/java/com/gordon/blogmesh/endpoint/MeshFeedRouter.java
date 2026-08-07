package com.gordon.blogmesh.endpoint;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.dto.PostCardDto;
import com.gordon.blogmesh.service.AgreementGate;
import com.gordon.blogmesh.service.LocalPostIndexService;
import com.gordon.blogmesh.service.NodeIdentityService;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class MeshFeedRouter {

    private static final DateTimeFormatter RFC822 = DateTimeFormatter
        .ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.ENGLISH)
        .withZone(ZoneOffset.UTC);

    private final PluginSettingsService settingsService;
    private final AgreementGate agreementGate;
    private final LocalPostIndexService localPostIndexService;
    private final NodeIdentityService nodeIdentityService;

    @Bean
    RouterFunction<ServerResponse> meshFeedRouterFunction() {
        return RouterFunctions.route()
            .GET("/mesh/feed.xml", this::feed)
            .build();
    }

    Mono<ServerResponse> feed(ServerRequest request) {
        return settingsService.basic()
            .flatMap(settings -> {
                try {
                    agreementGate.requireMeshOpen(settings);
                } catch (ResponseStatusException e) {
                    return Mono.error(e);
                }
                return render(settings);
            });
    }

    private Mono<ServerResponse> render(MeshSettings settings) {
        return Mono.zip(
                nodeIdentityService.buildNodeInfo(),
                localPostIndexService.listExposedPosts(settings, 1, 50)
            )
            .map(tuple -> {
                var node = tuple.getT1();
                var page = tuple.getT2();
                String items = page.getItems().stream()
                    .map(this::itemXml)
                    .collect(Collectors.joining());
                String xml = """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <rss version="2.0">
                      <channel>
                        <title>%s</title>
                        <link>%s</link>
                        <description>Blog Mesh posts mirror</description>
                        %s
                      </channel>
                    </rss>
                    """.formatted(
                    escape(node.getSiteName()),
                    escape(node.getBaseUrl()),
                    items
                );
                return xml;
            })
            .flatMap(xml -> ServerResponse.ok()
                .contentType(MediaType.APPLICATION_RSS_XML)
                .bodyValue(xml));
    }

    private String itemXml(PostCardDto card) {
        String pubDate = card.getPublishedAt() == null ? "" : RFC822.format(card.getPublishedAt());
        return """
            <item>
              <title>%s</title>
              <link>%s</link>
              <guid isPermaLink="true">%s</guid>
              <description>%s</description>
              <pubDate>%s</pubDate>
            </item>
            """.formatted(
            escape(card.getTitle()),
            escape(card.getPermalink()),
            escape(card.getPermalink()),
            escape(card.getSummary()),
            escape(pubDate)
        );
    }

    static String escape(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        return raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
    }
}
