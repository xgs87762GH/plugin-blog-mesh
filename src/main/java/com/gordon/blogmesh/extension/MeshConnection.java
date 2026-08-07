package com.gordon.blogmesh.extension;

import com.gordon.blogmesh.constant.MeshConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

@Data
@EqualsAndHashCode(callSuper = true)
@GVK(group = MeshConstants.EXTENSION_GROUP, version = MeshConstants.API_VERSION,
    kind = "MeshConnection", plural = "meshconnections", singular = "meshconnection")
public class MeshConnection extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private Spec spec;

    @Data
    public static class Spec {
        private String peerName;
        private String peerNodeId;
        private Boolean displayEnabled = true;
        private Instant lastSyncAt;
        private Boolean inboundAck = false;
    }
}
