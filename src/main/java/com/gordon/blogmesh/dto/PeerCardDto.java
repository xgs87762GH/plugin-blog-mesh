package com.gordon.blogmesh.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PeerCardDto {
    private String nodeId;
    private String baseUrl;
    private String siteName;
    private String protocolVersion;
    private String pluginVersion;
}
