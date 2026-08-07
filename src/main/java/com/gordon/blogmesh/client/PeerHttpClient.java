package com.gordon.blogmesh.client;

import com.gordon.blogmesh.service.SsrfGuard;
import java.net.URI;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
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

    public <T> Mono<T> getJson(URI base, String path, Class<T> type) {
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
            .bodyToMono(Void.class)
            .then();
    }

    private URI resolve(URI base, String path) {
        URI validatedBase = ssrfGuard.normalizeAndValidate(base.toString());
        URI combined = UriComponentsBuilder.fromUri(validatedBase)
            .path(path.startsWith("/") ? path : "/" + path)
            .build(true)
            .toUri();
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
