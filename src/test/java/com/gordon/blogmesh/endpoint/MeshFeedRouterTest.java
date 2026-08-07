package com.gordon.blogmesh.endpoint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.dto.NodeInfo;
import com.gordon.blogmesh.dto.PageResult;
import com.gordon.blogmesh.dto.PostCardDto;
import com.gordon.blogmesh.service.AgreementGate;
import com.gordon.blogmesh.service.LocalPostIndexService;
import com.gordon.blogmesh.service.NodeIdentityService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.reactive.function.server.MockServerRequest;
import org.springframework.web.reactive.function.server.EntityResponse;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class MeshFeedRouterTest {

    @Mock
    PluginSettingsService settingsService;
    @Mock
    LocalPostIndexService localPostIndexService;
    @Mock
    NodeIdentityService nodeIdentityService;

    AgreementGate agreementGate = new AgreementGate();
    MeshFeedRouter router;

    @BeforeEach
    void setUp() {
        router = new MeshFeedRouter(settingsService, agreementGate, localPostIndexService, nodeIdentityService);
    }

    @Test
    void rejectsWhenMeshClosed() {
        MeshSettings settings = new MeshSettings();
        settings.setAgreementAccepted(false);
        when(settingsService.basic()).thenReturn(Mono.just(settings));

        StepVerifier.create(router.feed(MockServerRequest.builder().build()))
            .expectErrorSatisfies(err -> {
                assertTrue(err instanceof ResponseStatusException);
                assertEquals(HttpStatus.FORBIDDEN, ((ResponseStatusException) err).getStatusCode());
            })
            .verify();
    }

    @Test
    void rendersRssWhenOpen() {
        MeshSettings settings = new MeshSettings();
        settings.setAgreementAccepted(true);
        settings.setMeshEnabled(true);
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        when(nodeIdentityService.buildNodeInfo()).thenReturn(Mono.just(NodeInfo.builder()
            .siteName("Demo")
            .baseUrl("https://demo.example")
            .build()));
        when(localPostIndexService.listExposedPosts(eq(settings), anyInt(), anyInt()))
            .thenReturn(Mono.just(PageResult.of(List.of(
                PostCardDto.builder()
                    .title("Hello")
                    .summary("World")
                    .permalink("https://demo.example/p/1")
                    .publishedAt(Instant.parse("2026-01-02T00:00:00Z"))
                    .build()
            ), 1, 50)));

        StepVerifier.create(router.feed(MockServerRequest.builder().build()))
            .assertNext(response -> {
                assertEquals(HttpStatus.OK, response.statusCode());
                @SuppressWarnings("unchecked")
                EntityResponse<String> entity = (EntityResponse<String>) response;
                String body = entity.entity();
                assertTrue(body.contains("<rss"));
                assertTrue(body.contains("Hello"));
                assertTrue(body.contains("https://demo.example/p/1"));
            })
            .verifyComplete();
    }

    @Test
    void escapeXmlSpecialChars() {
        assertEquals("&lt;a&amp;b&gt;", MeshFeedRouter.escape("<a&b>"));
    }
}
