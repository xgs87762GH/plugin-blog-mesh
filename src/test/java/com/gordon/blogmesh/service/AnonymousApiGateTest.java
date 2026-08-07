package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.gordon.blogmesh.config.MeshSettings;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gate behavior for anonymous posts/peers/connections paths.
 */
class AnonymousApiGateTest {

    private final AgreementGate gate = new AgreementGate();

    @Test
    void gatedApisRequireAgreementAndMeshEnabled() {
        MeshSettings closed = new MeshSettings();
        closed.setAgreementAccepted(false);
        closed.setMeshEnabled(false);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
            () -> gate.requireMeshOpen(closed));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void openWhenAcceptedAndEnabled() {
        MeshSettings open = new MeshSettings();
        open.setAgreementAccepted(true);
        open.setMeshEnabled(true);
        gate.requireMeshOpen(open);
    }
}
