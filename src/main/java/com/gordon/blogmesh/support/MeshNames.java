package com.gordon.blogmesh.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class MeshNames {

    private MeshNames() {}

    public static String peerName(String nodeId) {
        return "peer-" + sha1Prefix(nodeId, 12);
    }

    public static String cardName(String peerNodeId, String permalink) {
        return "card-" + sha1Prefix(peerNodeId + "\n" + permalink, 16);
    }

    public static String gravestoneName(String nodeId, String baseUrl) {
        if (nodeId != null && !nodeId.isBlank()) {
            return "gs-" + sha1Prefix(nodeId, 12);
        }
        if (baseUrl != null && !baseUrl.isBlank()) {
            return "gs-url-" + sha1Prefix(baseUrl.trim().toLowerCase(), 12);
        }
        return "";
    }

    public static String sha1Prefix(String input, int len) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            String hex = HexFormat.of().formatHex(
                digest.digest(input.getBytes(StandardCharsets.UTF_8)));
            return hex.substring(0, Math.min(len, hex.length()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
