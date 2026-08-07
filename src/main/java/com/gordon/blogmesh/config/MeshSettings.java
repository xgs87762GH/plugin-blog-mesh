package com.gordon.blogmesh.config;

import com.gordon.blogmesh.constant.MeshConstants;
import java.time.Instant;
import lombok.Data;

@Data
public class MeshSettings {
    public static final String GROUP = MeshConstants.SETTINGS_GROUP;

    private Boolean agreementAccepted = false;
    private Instant acceptedAt;
    private String agreementVersion;
    private String license = MeshConstants.DEFAULT_LICENSE;
    private String licenseUrl;
    private String exposeMode = "PUBLIC_ONLY"; // PUBLIC_ONLY | ALL_PUBLISHED
    private Boolean meshEnabled = false;
    private Integer syncIntervalMinutes = 30;
    private Integer healthIntervalMinutes = 10;
    private Integer discoveryMaxPeers = 200;

    public boolean isAgreementAccepted() {
        return Boolean.TRUE.equals(agreementAccepted);
    }

    public boolean isMeshEnabled() {
        return Boolean.TRUE.equals(meshEnabled);
    }

    public int safeSyncIntervalMinutes() {
        return syncIntervalMinutes == null || syncIntervalMinutes < 1 ? 30 : syncIntervalMinutes;
    }

    public int safeHealthIntervalMinutes() {
        return healthIntervalMinutes == null || healthIntervalMinutes < 1 ? 10 : healthIntervalMinutes;
    }

    public int safeDiscoveryMaxPeers() {
        return discoveryMaxPeers == null || discoveryMaxPeers < 1 ? 200 : discoveryMaxPeers;
    }
}
