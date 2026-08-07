package com.gordon.blogmesh.dto;

import lombok.Data;

@Data
public class ConnectionRegisterRequest {
    private String nodeId;
    private String baseUrl;
    private String siteName;
    private String pluginVersion;
    private String protocolVersion;
}
