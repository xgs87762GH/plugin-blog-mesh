package com.gordon.blogmesh.support;

import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;

public final class ClientIpResolver {

    private ClientIpResolver() {}

    public static String resolve(ServerWebExchange exchange) {
        if (exchange == null) {
            return "unknown";
        }
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        var address = exchange.getRequest().getRemoteAddress();
        if (address != null && address.getAddress() != null) {
            return address.getAddress().getHostAddress();
        }
        return "unknown";
    }
}
