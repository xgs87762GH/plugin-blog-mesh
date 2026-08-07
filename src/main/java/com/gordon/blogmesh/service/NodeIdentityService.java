package com.gordon.blogmesh.service;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.dto.HealthInfo;
import com.gordon.blogmesh.dto.NodeInfo;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.infra.ExternalUrlSupplier;
import run.halo.app.infra.SystemInfoGetter;
import run.halo.app.plugin.PluginContext;

/**
 * Resolves stable node identity from the site external URL (sha256).
 * URL changes will rotate nodeId; acceptable for MVP.
 */
@Service
@RequiredArgsConstructor
public class NodeIdentityService {

    private final ExternalUrlSupplier externalUrlSupplier;
    private final SystemInfoGetter systemInfoGetter;
    private final PluginSettingsService settingsService;
    private final PluginContext pluginContext;
    private final LocalPostIndexService localPostIndexService;

    public Mono<String> nodeId() {
        return resolveBaseUrl().map(NodeIdentityService::sha256Hex);
    }

    public Mono<NodeInfo> buildNodeInfo() {
        return Mono.zip(settingsService.basic(), nodeId(), resolveBaseUrl(), resolveSiteName())
            .flatMap(tuple -> {
                MeshSettings settings = tuple.getT1();
                String id = tuple.getT2();
                String baseUrl = tuple.getT3();
                String siteName = tuple.getT4();
                return localPostIndexService.countExposedPosts(settings)
                    .defaultIfEmpty(0L)
                    .map(count -> NodeInfo.builder()
                        .siteName(siteName)
                        .baseUrl(baseUrl)
                        .nodeId(id)
                        .pluginVersion(pluginContext.getVersion())
                        .protocolVersion(MeshConstants.PROTOCOL_VERSION)
                        .exposeMode(settings.getExposeMode())
                        .license(settings.getLicense())
                        .licenseUrl(settings.getLicenseUrl())
                        .agreementAccepted(settings.isAgreementAccepted())
                        .meshEnabled(settings.isMeshEnabled())
                        .postCount(count)
                        .build());
            });
    }

    public Mono<HealthInfo> buildHealthInfo() {
        return settingsService.basic()
            .map(settings -> HealthInfo.builder()
                .status("UP")
                .protocolVersion(MeshConstants.PROTOCOL_VERSION)
                .agreementAccepted(settings.isAgreementAccepted())
                .meshEnabled(settings.isMeshEnabled())
                .serverTime(Instant.now())
                .build());
    }

    private Mono<String> resolveBaseUrl() {
        return Mono.fromSupplier(() -> {
            URI uri = externalUrlSupplier.get();
            if (uri == null) {
                return "";
            }
            String raw = uri.toString();
            if (raw.endsWith("/")) {
                return raw.substring(0, raw.length() - 1);
            }
            return raw;
        });
    }

    private Mono<String> resolveSiteName() {
        return systemInfoGetter.get()
            .map(info -> StringUtils.hasText(info.getTitle()) ? info.getTitle() : "Halo")
            .defaultIfEmpty("Halo");
    }

    static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
