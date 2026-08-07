package com.gordon.blogmesh;

import com.gordon.blogmesh.scheduler.MeshScheduler;
import com.gordon.blogmesh.service.MeshRateLimiterSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import run.halo.app.extension.SchemeManager;
import run.halo.app.plugin.PluginContext;

@ExtendWith(MockitoExtension.class)
class PluginBlogMeshPluginTest {

    @Mock
    PluginContext context;

    @Mock
    SchemeManager schemeManager;

    @Mock
    MeshRateLimiterSupport rateLimiterSupport;

    @Mock
    MeshScheduler meshScheduler;

    @InjectMocks
    PluginBlogMeshPlugin plugin;

    @Test
    void contextLoads() {
        plugin.start();
        plugin.stop();
    }
}
