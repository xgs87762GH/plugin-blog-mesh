package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import org.junit.jupiter.api.Test;

class SsrfGuardTest {

    private final SsrfGuard guard = new SsrfGuard();

    @Test
    void normalizesTrailingSlash() {
        // Use public IP literal so the test does not depend on outbound DNS.
        URI uri = guard.normalizeAndValidate("https://1.1.1.1/");
        assertEquals("https://1.1.1.1", uri.toString());
    }

    @Test
    void rejectsLoopback() {
        assertThrows(IllegalArgumentException.class,
            () -> guard.normalizeAndValidate("http://127.0.0.1"));
    }

    @Test
    void rejectsPrivateLan() {
        assertThrows(IllegalArgumentException.class,
            () -> guard.normalizeAndValidate("http://192.168.1.1"));
    }

    @Test
    void rejectsFileScheme() {
        assertThrows(IllegalArgumentException.class,
            () -> guard.normalizeAndValidate("file:///etc/passwd"));
    }

    @Test
    void allowsPrivateWhenFlagEnabled() {
        URI uri = guard.normalizeAndValidate("http://192.168.1.1", true);
        assertEquals("http://192.168.1.1", uri.toString());
    }
}
