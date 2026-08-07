package com.gordon.blogmesh.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NodeInfo {
    private String siteName;
    private String baseUrl;
    private String nodeId;
    private String pluginVersion;
    private String protocolVersion;
    private String exposeMode;
    private String license;
    private String licenseUrl;
    private boolean agreementAccepted;
    private boolean meshEnabled;
    private long postCount;
}
