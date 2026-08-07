package com.gordon.blogmesh.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.HashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ConfigMap;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.plugin.PluginContext;
import run.halo.app.plugin.ReactiveSettingFetcher;

@Service
@RequiredArgsConstructor
public class PluginSettingsService {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
        .registerModule(new JavaTimeModule())
        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final ReactiveSettingFetcher settingFetcher;
    private final ReactiveExtensionClient client;
    private final PluginContext pluginContext;

    public Mono<MeshSettings> basic() {
        return settingFetcher
            .fetch(MeshSettings.GROUP, MeshSettings.class)
            .defaultIfEmpty(new MeshSettings());
    }

    public Mono<MeshSettings> updateBasic(UnaryOperator<MeshSettings> mutator) {
        String name = pluginContext.getConfigMapName();
        return client.fetch(ConfigMap.class, name)
            .flatMap(cm -> applyUpdate(cm, mutator))
            .switchIfEmpty(Mono.defer(() -> {
                ConfigMap cm = new ConfigMap();
                Metadata metadata = new Metadata();
                metadata.setName(name);
                cm.setMetadata(metadata);
                cm.setData(new HashMap<>());
                return client.create(cm).flatMap(created -> applyUpdate(created, mutator));
            }));
    }

    private Mono<MeshSettings> applyUpdate(ConfigMap cm, UnaryOperator<MeshSettings> mutator) {
        MeshSettings current = readGroup(cm);
        MeshSettings updated = mutator.apply(current == null ? new MeshSettings() : current);
        Map<String, String> data = cm.getData() == null ? new HashMap<>() : new HashMap<>(cm.getData());
        try {
            data.put(MeshSettings.GROUP, OBJECT_MAPPER.writeValueAsString(updated));
        } catch (JsonProcessingException e) {
            return Mono.error(e);
        }
        cm.setData(data);
        return client.update(cm).thenReturn(updated);
    }

    private MeshSettings readGroup(ConfigMap cm) {
        if (cm.getData() == null || !StringUtils.hasText(cm.getData().get(MeshSettings.GROUP))) {
            return new MeshSettings();
        }
        try {
            return OBJECT_MAPPER.readValue(cm.getData().get(MeshSettings.GROUP), MeshSettings.class);
        } catch (JsonProcessingException e) {
            return new MeshSettings();
        }
    }
}
