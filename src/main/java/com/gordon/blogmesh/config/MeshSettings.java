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
    /** Docker/本地联调时可开启；生产环境务必关闭 */
    private Boolean allowPrivateNetwork = false;
    /**
     * 可选：对外宣告的 baseUrl（Docker 互连可填 http://halo-a:8090）。
     * 为空时回退 ExternalUrlSupplier。
     */
    private String publicBaseUrl;
    /** 首次启动生成并持久化，避免空 baseUrl 导致多站 nodeId 碰撞 */
    private String nodeId;
    /** 健康检查连续失败达到该次数后软降级为 discovered，默认 3 */
    private Integer peerHealthFailDeleteThreshold = 3;
    /** 软降级后保留天数，超时硬删；默认 30；0 表示不自动硬删 */
    private Integer peerUnhealthyRetainDays = 30;
    /** 本地墓碑保留天数（Gossip 跳过），默认 90 */
    private Integer peerGravestoneRetainDays = 90;
    /** 最大已连接博客数（discovered/blocked 不计），默认 200 */
    private Integer maxConnectPeers = 200;

    public boolean isAgreementAccepted() {
        return Boolean.TRUE.equals(agreementAccepted);
    }

    public boolean isMeshEnabled() {
        return Boolean.TRUE.equals(meshEnabled);
    }

    public boolean isAllowPrivateNetwork() {
        return Boolean.TRUE.equals(allowPrivateNetwork);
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

    public int safePeerHealthFailDeleteThreshold() {
        if (peerHealthFailDeleteThreshold == null || peerHealthFailDeleteThreshold < 1) {
            return 3;
        }
        return Math.min(peerHealthFailDeleteThreshold, 50);
    }

    public int safePeerUnhealthyRetainDays() {
        if (peerUnhealthyRetainDays == null || peerUnhealthyRetainDays < 0) {
            return 30;
        }
        return Math.min(peerUnhealthyRetainDays, 3650);
    }

    public int safePeerGravestoneRetainDays() {
        if (peerGravestoneRetainDays == null || peerGravestoneRetainDays < 1) {
            return 90;
        }
        return Math.min(peerGravestoneRetainDays, 3650);
    }

    public int safeMaxConnectPeers() {
        if (maxConnectPeers == null || maxConnectPeers < 1) {
            return 200;
        }
        return Math.min(maxConnectPeers, 500);
    }
}
