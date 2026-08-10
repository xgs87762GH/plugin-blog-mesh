package com.gordon.blogmesh.extension;

import com.gordon.blogmesh.constant.MeshConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * Local tombstone: skip re-adding a dead site via Gossip until expiresAt.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(group = MeshConstants.EXTENSION_GROUP, version = MeshConstants.API_VERSION,
    kind = "MeshGravestone", plural = "meshgravestones", singular = "meshgravestone")
public class MeshGravestone extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private Spec spec;

    @Data
    public static class Spec {
        private String nodeId;
        private String baseUrl;
        private String reason;
        private Instant createdAt;
        private Instant expiresAt;
    }
}
