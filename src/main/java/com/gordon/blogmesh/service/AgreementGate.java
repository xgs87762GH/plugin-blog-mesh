package com.gordon.blogmesh.service;

import com.gordon.blogmesh.config.MeshSettings;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AgreementGate {

    public boolean isOpen(MeshSettings settings) {
        return settings != null && settings.isAgreementAccepted() && settings.isMeshEnabled();
    }

    public void requireMeshOpen(MeshSettings settings) {
        if (!isOpen(settings)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Blog Mesh requires agreement acceptance and meshEnabled=true");
        }
    }
}
