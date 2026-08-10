package com.gordon.blogmesh.extension;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import run.halo.app.extension.Scheme;

class ExtensionGvkTest {

    @Test
    void meshPeerGvk() {
        var gvk = Scheme.getGvkFromType(MeshPeer.class);
        assertEquals("blogmesh.halo.run", gvk.group());
        assertEquals("v1alpha1", gvk.version());
        assertEquals("MeshPeer", gvk.kind());
    }

    @Test
    void meshConnectionGvk() {
        var gvk = Scheme.getGvkFromType(MeshConnection.class);
        assertEquals("blogmesh.halo.run", gvk.group());
        assertEquals("v1alpha1", gvk.version());
        assertEquals("MeshConnection", gvk.kind());
    }

    @Test
    void remotePostCardGvk() {
        var gvk = Scheme.getGvkFromType(RemotePostCard.class);
        assertEquals("blogmesh.halo.run", gvk.group());
        assertEquals("v1alpha1", gvk.version());
        assertEquals("RemotePostCard", gvk.kind());
    }

    @Test
    void inboundConnectionGvk() {
        var gvk = Scheme.getGvkFromType(InboundConnection.class);
        assertEquals("blogmesh.halo.run", gvk.group());
        assertEquals("v1alpha1", gvk.version());
        assertEquals("InboundConnection", gvk.kind());
    }

    @Test
    void meshGravestoneGvk() {
        var gvk = Scheme.getGvkFromType(MeshGravestone.class);
        assertEquals("blogmesh.halo.run", gvk.group());
        assertEquals("v1alpha1", gvk.version());
        assertEquals("MeshGravestone", gvk.kind());
    }
}
