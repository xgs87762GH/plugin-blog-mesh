package com.gordon.blogmesh;

import com.gordon.blogmesh.extension.InboundConnection;
import com.gordon.blogmesh.extension.MeshConnection;
import com.gordon.blogmesh.extension.MeshGravestone;
import com.gordon.blogmesh.extension.MeshPeer;
import com.gordon.blogmesh.extension.RemotePostCard;
import com.gordon.blogmesh.scheduler.MeshScheduler;
import com.gordon.blogmesh.service.MeshRateLimiterSupport;
import java.time.Instant;
import org.springframework.stereotype.Component;
import run.halo.app.extension.Scheme;
import run.halo.app.extension.SchemeManager;
import run.halo.app.extension.index.IndexSpecs;
import run.halo.app.plugin.BasePlugin;
import run.halo.app.plugin.PluginContext;

@Component
public class PluginBlogMeshPlugin extends BasePlugin {

    private final SchemeManager schemeManager;
    private final MeshRateLimiterSupport rateLimiterSupport;
    private final MeshScheduler meshScheduler;

    public PluginBlogMeshPlugin(PluginContext pluginContext, SchemeManager schemeManager,
        MeshRateLimiterSupport rateLimiterSupport, MeshScheduler meshScheduler) {
        super(pluginContext);
        this.schemeManager = schemeManager;
        this.rateLimiterSupport = rateLimiterSupport;
        this.meshScheduler = meshScheduler;
    }

    @Override
    public void start() {
        schemeManager.register(MeshPeer.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<MeshPeer, String>single("spec.nodeId", String.class)
                .indexFunc(peer -> peer.getSpec() == null ? null : peer.getSpec().getNodeId()));
            indexSpecs.add(IndexSpecs.<MeshPeer, String>single("spec.status", String.class)
                .indexFunc(peer -> peer.getSpec() == null ? null : peer.getSpec().getStatus()));
            indexSpecs.add(IndexSpecs.<MeshPeer, String>single("spec.source", String.class)
                .indexFunc(peer -> peer.getSpec() == null ? null : peer.getSpec().getSource()));
        });
        schemeManager.register(MeshConnection.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<MeshConnection, String>single("spec.peerNodeId", String.class)
                .indexFunc(c -> c.getSpec() == null ? null : c.getSpec().getPeerNodeId()));
            indexSpecs.add(IndexSpecs.<MeshConnection, Boolean>single("spec.displayEnabled", Boolean.class)
                .indexFunc(c -> c.getSpec() == null ? null : c.getSpec().getDisplayEnabled()));
        });
        schemeManager.register(RemotePostCard.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<RemotePostCard, String>single("spec.peerNodeId", String.class)
                .indexFunc(c -> c.getSpec() == null ? null : c.getSpec().getPeerNodeId()));
            indexSpecs.add(IndexSpecs.<RemotePostCard, String>single("spec.permalink", String.class)
                .indexFunc(c -> c.getSpec() == null ? null : c.getSpec().getPermalink()));
            indexSpecs.add(IndexSpecs.<RemotePostCard, Instant>single("spec.publishedAt", Instant.class)
                .indexFunc(c -> c.getSpec() == null ? null : c.getSpec().getPublishedAt()));
        });
        schemeManager.register(InboundConnection.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<InboundConnection, String>single("spec.remoteNodeId", String.class)
                .indexFunc(c -> c.getSpec() == null ? null : c.getSpec().getRemoteNodeId()));
        });
        schemeManager.register(MeshGravestone.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<MeshGravestone, String>single("spec.nodeId", String.class)
                .indexFunc(g -> g.getSpec() == null ? null : g.getSpec().getNodeId()));
        });
        meshScheduler.start();
    }

    @Override
    public void stop() {
        meshScheduler.stop();
        rateLimiterSupport.clear();
        schemeManager.unregister(Scheme.buildFromType(MeshPeer.class));
        schemeManager.unregister(Scheme.buildFromType(MeshConnection.class));
        schemeManager.unregister(Scheme.buildFromType(RemotePostCard.class));
        schemeManager.unregister(Scheme.buildFromType(InboundConnection.class));
        schemeManager.unregister(Scheme.buildFromType(MeshGravestone.class));
    }
}
