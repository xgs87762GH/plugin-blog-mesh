package com.gordon.blogmesh.constant;

public final class MeshConstants {
    public static final String PROTOCOL_VERSION = "1";
    public static final String ANONYMOUS_API_GROUP = "anonymous.blogmesh.halo.run";
    public static final String CONSOLE_API_GROUP = "console.api.blogmesh.halo.run";
    public static final String EXTENSION_GROUP = "blogmesh.halo.run";
    public static final String API_VERSION = "v1alpha1";
    public static final String SETTINGS_GROUP = "basic";
    public static final String DEFAULT_LICENSE = "CC-BY-4.0";
    public static final String AGREEMENT_VERSION = "1";
    public static final String ANONYMOUS_API_BASE_PATH =
        "/apis/" + ANONYMOUS_API_GROUP + "/" + API_VERSION;

    private MeshConstants() {}
}
