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
    kind = "MeshPeer", plural = "meshpeers", singular = "meshpeer")
public class MeshPeer extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private Spec spec;

    @Data
    public static class Spec {
        private String baseUrl;
        private String nodeId;
        private String displayName;
/** discovered | connected | blocked（亚健康用 fail-count，不单独占 status） */
        private String status;
        /** {@link com.gordon.blogmesh.constant.PeerSource} */
        private String source;
        private Instant lastHealthAt;
        private String lastError;
        private String protocolVersion;
    }
}
