package com.gordon.blogmesh.service;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class SsrfGuard {

    public URI normalizeAndValidate(String rawUrl) {
        return normalizeAndValidate(rawUrl, false);
    }

    public URI normalizeAndValidate(String rawUrl, boolean allowPrivateNetwork) {
        if (!StringUtils.hasText(rawUrl)) {
            throw new IllegalArgumentException("URL is blank");
        }
        URI uri;
        try {
            uri = new URI(rawUrl.trim()).normalize();
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid URL", e);
        }
        String scheme = uri.getScheme();
        if (scheme == null
            || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw new IllegalArgumentException("Only http/https allowed");
        }
        if (StringUtils.hasText(uri.getUserInfo())) {
            throw new IllegalArgumentException("URL must not contain userinfo");
        }
        String host = uri.getHost();
        if (!StringUtils.hasText(host)) {
            throw new IllegalArgumentException("URL host is required");
        }
        String lowerHost = host.toLowerCase();
        if (!allowPrivateNetwork
            && ("localhost".equals(lowerHost) || lowerHost.endsWith(".localhost"))) {
            throw new IllegalArgumentException("Loopback host blocked");
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (!allowPrivateNetwork && isBlockedAddress(address)) {
                    throw new IllegalArgumentException("Private or loopback address blocked");
                }
            }
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Unable to resolve host", e);
        }
        String path = uri.getRawPath();
        if (path != null && path.endsWith("/") && path.length() > 1) {
            path = path.substring(0, path.length() - 1);
        }
        if ("/".equals(path)) {
            path = "";
        }
        try {
            return new URI(scheme.toLowerCase(), null, host, uri.getPort(),
                path == null || path.isEmpty() ? null : path,
                uri.getRawQuery(), null);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Failed to normalize URL", e);
        }
    }

    private static boolean isBlockedAddress(InetAddress address) {
        return address.isAnyLocalAddress()
            || address.isLoopbackAddress()
            || address.isLinkLocalAddress()
            || address.isSiteLocalAddress()
            || address.isMulticastAddress();
    }
}
