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
    kind = "RemotePostCard", plural = "remotepostcards", singular = "remotepostcard")
public class RemotePostCard extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private Spec spec;

    @Data
    public static class Spec {
        private String peerNodeId;
        private String peerDisplayName;
        private String title;
        private String summary;
        private String cover;
        private String permalink;
        private Instant publishedAt;
        private Instant updatedAt;
        private String license;
        private Boolean stale = false;
        private Integer visitCount;
        private Integer upvoteCount;
        private Integer commentCount;
    }
}
