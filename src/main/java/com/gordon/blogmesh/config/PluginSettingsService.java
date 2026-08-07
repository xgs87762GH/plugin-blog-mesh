package com.gordon.blogmesh.config;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import run.halo.app.plugin.ReactiveSettingFetcher;

@Service
@RequiredArgsConstructor
public class PluginSettingsService {

    private final ReactiveSettingFetcher settingFetcher;

    public Mono<MeshSettings> basic() {
        return settingFetcher
            .fetch(MeshSettings.GROUP, MeshSettings.class)
            .defaultIfEmpty(new MeshSettings());
    }
}
