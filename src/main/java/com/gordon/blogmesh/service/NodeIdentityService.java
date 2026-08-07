package com.gordon.blogmesh.service;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import com.gordon.blogmesh.constant.MeshConstants;
import com.gordon.blogmesh.dto.HealthInfo;
import com.gordon.blogmesh.dto.NodeInfo;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import reactor.util.function.Tuple2;
import reactor.util.function.Tuples;
import run.halo.app.infra.ExternalUrlSupplier;
import run.halo.app.infra.SystemInfoGetter;
import run.halo.app.plugin.PluginContext;

/**
 * Node identity: persisted UUID in plugin settings (stable across empty external URL).
 * Advertised baseUrl prefers settings.publicBaseUrl, then Halo ExternalUrlSupplier.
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
        return ensureNodeIdAndSettings().map(Tuple2::getT2);
    }

    public Mono<NodeInfo> buildNodeInfo() {
        return ensureNodeIdAndSettings()
            .flatMap(tuple -> {
                MeshSettings settings = tuple.getT1();
                String id = tuple.getT2();
                String baseUrl = resolveBaseUrl(settings);
                return resolveSiteName()
                    .flatMap(siteName -> localPostIndexService.countExposedPosts(settings)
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
                            .build()));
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

    private Mono<Tuple2<MeshSettings, String>> ensureNodeIdAndSettings() {
        return settingsService.basic().flatMap(settings -> {
            if (StringUtils.hasText(settings.getNodeId())) {
                return Mono.just(Tuples.of(settings, settings.getNodeId()));
            }
            String generated = UUID.randomUUID().toString().replace("-", "");
            return settingsService.updateBasic(current -> {
                if (!StringUtils.hasText(current.getNodeId())) {
                    current.setNodeId(generated);
                }
                return current;
            }).map(updated -> {
                String id = StringUtils.hasText(updated.getNodeId()) ? updated.getNodeId() : generated;
                return Tuples.of(updated, id);
            });
        });
    }

    private String resolveBaseUrl(MeshSettings settings) {
        if (StringUtils.hasText(settings.getPublicBaseUrl())) {
            return stripTrailingSlash(settings.getPublicBaseUrl().trim());
        }
        URI uri = externalUrlSupplier.get();
        if (uri == null || !uri.isAbsolute() || !StringUtils.hasText(uri.getHost())) {
            return "";
        }
        return stripTrailingSlash(uri.toString());
    }

    private Mono<String> resolveSiteName() {
        return systemInfoGetter.get()
            .map(info -> StringUtils.hasText(info.getTitle()) ? info.getTitle() : "Halo")
            .defaultIfEmpty("Halo");
    }

    private static String stripTrailingSlash(String raw) {
        if (raw.endsWith("/") && raw.length() > 1) {
            return raw.substring(0, raw.length() - 1);
        }
        return raw;
    }
}
