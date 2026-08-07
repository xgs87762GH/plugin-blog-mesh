package com.gordon.blogmesh.service;

import com.gordon.blogmesh.dto.ConnectionRegisterRequest;
import com.gordon.blogmesh.extension.InboundConnection;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@Service
@RequiredArgsConstructor
public class InboundConnectionService {

    private final ReactiveExtensionClient client;

    public Mono<InboundConnection> upsert(ConnectionRegisterRequest request, String userAgent) {
        if (request == null || !StringUtils.hasText(request.getNodeId())) {
            return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "nodeId required"));
        }
        String name = inboundName(request.getNodeId());
        Instant now = Instant.now();
        return client.fetch(InboundConnection.class, name)
            .flatMap(existing -> {
                InboundConnection.Spec spec = existing.getSpec();
                if (spec == null) {
                    spec = new InboundConnection.Spec();
                    existing.setSpec(spec);
                }
                spec.setRemoteNodeId(request.getNodeId());
                if (StringUtils.hasText(request.getBaseUrl())) {
                    spec.setRemoteBaseUrl(request.getBaseUrl());
                }
                if (StringUtils.hasText(request.getSiteName())) {
                    spec.setRemoteSiteName(request.getSiteName());
                }
                spec.setLastSeenAt(now);
                if (StringUtils.hasText(userAgent)) {
                    spec.setUserAgent(userAgent);
                }
                return client.update(existing);
            })
            .switchIfEmpty(Mono.defer(() -> {
                InboundConnection created = new InboundConnection();
                Metadata metadata = new Metadata();
                metadata.setName(name);
                created.setMetadata(metadata);
                InboundConnection.Spec spec = new InboundConnection.Spec();
                spec.setRemoteNodeId(request.getNodeId());
                spec.setRemoteBaseUrl(request.getBaseUrl());
                spec.setRemoteSiteName(request.getSiteName());
                spec.setFirstSeenAt(now);
                spec.setLastSeenAt(now);
                spec.setUserAgent(userAgent);
                created.setSpec(spec);
                return client.create(created);
            }));
    }

    static String inboundName(String remoteNodeId) {
        return "in-" + sha1Prefix(remoteNodeId, 12);
    }

    private static String sha1Prefix(String input, int len) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            String hex = HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
            return hex.substring(0, Math.min(len, hex.length()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
