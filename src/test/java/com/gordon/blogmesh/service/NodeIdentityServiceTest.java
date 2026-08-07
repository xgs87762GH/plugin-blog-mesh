package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class NodeIdentityServiceTest {

    @Test
    void sha256IsStableForSameInput() {
        assertEquals(
            NodeIdentityService.sha256Hex("https://blog.example.com"),
            NodeIdentityService.sha256Hex("https://blog.example.com"));
    }

    @Test
    void sha256DiffersForDifferentUrls() {
        assertNotEquals(
            NodeIdentityService.sha256Hex("https://a.example.com"),
            NodeIdentityService.sha256Hex("https://b.example.com"));
    }
}
