package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.gordon.blogmesh.config.MeshSettings;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AgreementGateTest {

    private final AgreementGate gate = new AgreementGate();

    @Test
    void requireMeshOpen_rejectsWhenNotAccepted() {
        MeshSettings s = new MeshSettings();
        s.setAgreementAccepted(false);
        s.setMeshEnabled(true);
        assertThrows(ResponseStatusException.class, () -> gate.requireMeshOpen(s));
    }

    @Test
    void requireMeshOpen_rejectsWhenDisabled() {
        MeshSettings s = new MeshSettings();
        s.setAgreementAccepted(true);
        s.setMeshEnabled(false);
        assertThrows(ResponseStatusException.class, () -> gate.requireMeshOpen(s));
    }

    @Test
    void requireMeshOpen_allowsWhenAcceptedAndEnabled() {
        MeshSettings s = new MeshSettings();
        s.setAgreementAccepted(true);
        s.setMeshEnabled(true);
        assertDoesNotThrow(() -> gate.requireMeshOpen(s));
    }
}
