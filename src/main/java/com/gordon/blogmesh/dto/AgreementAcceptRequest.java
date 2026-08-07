package com.gordon.blogmesh.dto;

import lombok.Data;

@Data
public class AgreementAcceptRequest {
    private String license;
    private String licenseUrl;
    private String exposeMode;
}
