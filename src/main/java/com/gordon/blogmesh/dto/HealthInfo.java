package com.gordon.blogmesh.dto;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HealthInfo {
    /** UP | DOWN */
    private String status;
    private String protocolVersion;
    private boolean agreementAccepted;
    private boolean meshEnabled;
    private Instant serverTime;
}
