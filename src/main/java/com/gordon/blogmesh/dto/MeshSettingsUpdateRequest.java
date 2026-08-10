package com.gordon.blogmesh.dto;

import lombok.Data;

@Data
public class MeshSettingsUpdateRequest {
    private Boolean meshEnabled;
    private String exposeMode;
    private Integer syncIntervalMinutes;
    private Integer healthIntervalMinutes;
    private Integer discoveryMaxPeers;
    private Boolean allowPrivateNetwork;
    private String publicBaseUrl;
    private Integer peerHealthFailDeleteThreshold;
    private Integer peerUnhealthyRetainDays;
    private Integer peerGravestoneRetainDays;
    private Integer maxConnectPeers;
}
