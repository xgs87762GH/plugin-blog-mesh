package com.gordon.blogmesh.service;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MeshRateLimiterSupport {

    public static final String NAME_PREFIX = "bm-";

    private final RateLimiterRegistry rateLimiterRegistry;
    private final Set<String> createdNames = ConcurrentHashMap.newKeySet();

    private final RateLimiterConfig defaultConfig = RateLimiterConfig.custom()
        .limitForPeriod(60)
        .limitRefreshPeriod(Duration.ofMinutes(1))
        .timeoutDuration(Duration.ZERO)
        .build();

    private final RateLimiterConfig connectionsConfig = RateLimiterConfig.custom()
        .limitForPeriod(20)
        .limitRefreshPeriod(Duration.ofMinutes(1))
        .timeoutDuration(Duration.ZERO)
        .build();

    public boolean tryAcquire(String key) {
        return tryAcquire(key, defaultConfig);
    }

    public boolean tryAcquireConnection(String key) {
        return tryAcquire("conn:" + key, connectionsConfig);
    }

    private boolean tryAcquire(String key, RateLimiterConfig config) {
        String name = NAME_PREFIX + key;
        RateLimiter limiter = rateLimiterRegistry.rateLimiter(name, config);
        createdNames.add(name);
        return limiter.acquirePermission();
    }

    public void clear() {
        for (String name : createdNames) {
            rateLimiterRegistry.remove(name);
        }
        createdNames.clear();
    }
}
