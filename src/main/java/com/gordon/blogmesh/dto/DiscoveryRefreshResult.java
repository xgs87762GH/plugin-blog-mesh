package com.gordon.blogmesh.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscoveryRefreshResult {
    /** Newly created discovered peers in this run. */
    private int created;
    /** How many outbound connected peers were queried. */
    private int queriedPeers;
}
