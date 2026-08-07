package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.config.PluginSettingsService;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.infra.ExternalUrlSupplier;
import run.halo.app.infra.SystemInfo;
import run.halo.app.infra.SystemInfoGetter;
import run.halo.app.plugin.PluginContext;

@ExtendWith(MockitoExtension.class)
class NodeIdentityServiceTest {

    @Mock
    ExternalUrlSupplier externalUrlSupplier;
    @Mock
    SystemInfoGetter systemInfoGetter;
    @Mock
    PluginSettingsService settingsService;
    @Mock
    PluginContext pluginContext;
    @Mock
    LocalPostIndexService localPostIndexService;

    NodeIdentityService service;

    @BeforeEach
    void setUp() {
        service = new NodeIdentityService(externalUrlSupplier, systemInfoGetter, settingsService,
            pluginContext, localPostIndexService);
    }

    @Test
    void buildNodeInfoUsesPersistedNodeIdAndPublicBaseUrlOnce() {
        MeshSettings settings = new MeshSettings();
        settings.setNodeId("fixed-node");
        settings.setPublicBaseUrl("http://halo-a:8090/");
        settings.setAgreementAccepted(true);
        settings.setMeshEnabled(true);
        when(settingsService.basic()).thenReturn(Mono.just(settings));
        SystemInfo info = mock(SystemInfo.class);
        when(info.getTitle()).thenReturn("Site A");
        when(systemInfoGetter.get()).thenReturn(Mono.just(info));
        when(pluginContext.getVersion()).thenReturn("1.0.0");
        when(localPostIndexService.countExposedPosts(any())).thenReturn(Mono.just(3L));

        StepVerifier.create(service.buildNodeInfo())
            .assertNext(node -> {
                assertEquals("fixed-node", node.getNodeId());
                assertEquals("http://halo-a:8090", node.getBaseUrl());
                assertEquals("Site A", node.getSiteName());
                assertEquals(3L, node.getPostCount());
            })
            .verifyComplete();
    }

    @Test
    void nodeIdGeneratesAndPersistsWhenMissing() {
        MeshSettings empty = new MeshSettings();
        when(settingsService.basic()).thenReturn(Mono.just(empty));
        when(settingsService.updateBasic(any())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            UnaryOperator<MeshSettings> mutator = inv.getArgument(0);
            MeshSettings updated = mutator.apply(new MeshSettings());
            return Mono.just(updated);
        });

        StepVerifier.create(service.nodeId())
            .assertNext(id -> assertEquals(32, id.length()))
            .verifyComplete();
    }
}
