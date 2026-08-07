package com.gordon.blogmesh.client;

import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.service.SsrfGuard;
import java.net.URI;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

@Component
@RequiredArgsConstructor
public class PeerHttpClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(15);

    private final SsrfGuard ssrfGuard;
    private final WebClient.Builder webClientBuilder;

    public <T> Mono<T> getAnonymous(URI base, String resourcePath, Class<T> type) {
        return getJson(base, MeshConstants.ANONYMOUS_API_BASE_PATH + resourcePath, type);
    }

    public <T> Mono<T> getAnonymous(URI base, String resourcePath, ParameterizedTypeReference<T> type) {
        return getJson(base, MeshConstants.ANONYMOUS_API_BASE_PATH + resourcePath, type);
    }

    public Mono<Void> postAnonymous(URI base, String resourcePath, Object body) {
        return postJson(base, MeshConstants.ANONYMOUS_API_BASE_PATH + resourcePath, body);
    }

    public <T> Mono<T> getJson(URI base, String path, Class<T> type) {
        URI target = resolve(base, path);
        return client().get()
            .uri(target)
            .retrieve()
            .bodyToMono(type);
    }

    public <T> Mono<T> getJson(URI base, String path, ParameterizedTypeReference<T> type) {
        URI target = resolve(base, path);
        return client().get()
            .uri(target)
            .retrieve()
            .bodyToMono(type);
    }

    public Mono<Void> postJson(URI base, String path, Object body) {
        URI target = resolve(base, path);
        return client().post()
            .uri(target)
            .bodyValue(body)
            .retrieve()
            .toBodilessEntity()
            .then();
    }

    private URI resolve(URI base, String path) {
        URI validatedBase = ssrfGuard.normalizeAndValidate(base.toString());
        String pathPart = path;
        String query = null;
        int q = path.indexOf('?');
        if (q >= 0) {
            pathPart = path.substring(0, q);
            query = path.substring(q + 1);
        }
        var builder = UriComponentsBuilder.fromUri(validatedBase)
            .path(pathPart.startsWith("/") ? pathPart : "/" + pathPart);
        if (query != null) {
            builder.query(query);
        }
        URI combined = builder.build(true).toUri();
        return ssrfGuard.normalizeAndValidate(combined.toString());
    }

    private WebClient client() {
        HttpClient httpClient = HttpClient.create()
            .responseTimeout(RESPONSE_TIMEOUT)
            .followRedirect(true)
            .option(io.netty.channel.ChannelOption.CONNECT_TIMEOUT_MILLIS,
                (int) CONNECT_TIMEOUT.toMillis());
        return webClientBuilder
            .clone()
            .clientConnector(new ReactorClientHttpConnector(httpClient))
            .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(2 * 1024 * 1024))
            .filter((request, next) -> {
                ssrfGuard.normalizeAndValidate(request.url().toString());
                return next.exchange(request);
            })
            .build();
    }
}
