package com.gordon.blogmesh;

import org.springframework.stereotype.Component;
import run.halo.app.plugin.BasePlugin;
import run.halo.app.plugin.PluginContext;

@Component
public class PluginBlogMeshPlugin extends BasePlugin {

    public PluginBlogMeshPlugin(PluginContext pluginContext) {
        super(pluginContext);
    }

    @Override
    public void start() {
        // schemes registered in later tasks
    }

    @Override
    public void stop() {
        // cleanup in later tasks
    }
}
