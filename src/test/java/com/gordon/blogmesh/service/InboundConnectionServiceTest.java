package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class InboundConnectionServiceTest {

    @Test
    void inboundNameIsStable() {
        assertEquals(
            InboundConnectionService.inboundName("node-abc"),
            InboundConnectionService.inboundName("node-abc"));
        assertEquals("in-", InboundConnectionService.inboundName("x").substring(0, 3));
    }
}
