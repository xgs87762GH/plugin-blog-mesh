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
    kind = "InboundConnection", plural = "inboundconnections", singular = "inboundconnection")
public class InboundConnection extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private Spec spec;

    @Data
    public static class Spec {
        private String remoteNodeId;
        private String remoteBaseUrl;
        private String remoteSiteName;
        private Instant firstSeenAt;
        private Instant lastSeenAt;
        private String userAgent;
    }
}
