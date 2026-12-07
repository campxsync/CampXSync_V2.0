package com.campx.cadm.integration.security;

import java.net.InetAddress;
import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Connection-test endpoint allowlist + SSRF protection (US-037).
 * Blocks private, loopback and link-local targets; requires explicit host allowlist when configured.
 */
public final class EndpointAllowlistSsrfGuard {

    private static final Set<String> BLOCKED_HOSTS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "localhost", "metadata.google.internal", "metadata")));

    public static final class GuardException extends RuntimeException {
        private final String errorCode;

        public GuardException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }

    private EndpointAllowlistSsrfGuard() {
    }

    public static void assertSafeUrl(String rawUrl, Set<String> allowedHosts) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            throw new GuardException("CADM08_URL_REQUIRED", "URL is required");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new GuardException("CADM08_URL_INVALID", "URL is not valid");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!("https".equals(scheme) || "http".equals(scheme))) {
            throw new GuardException("CADM08_URL_SCHEME", "Only http/https URLs are permitted");
        }
        String host = uri.getHost();
        if (host == null || host.trim().isEmpty()) {
            throw new GuardException("CADM08_URL_HOST", "URL host is required");
        }
        String hostLower = host.toLowerCase(Locale.ROOT);
        if (BLOCKED_HOSTS.contains(hostLower)) {
            throw new GuardException("CADM08_SSRF_BLOCKED", "Host is blocked by SSRF policy");
        }
        if (allowedHosts != null && !allowedHosts.isEmpty() && !allowedHosts.contains(hostLower)) {
            throw new GuardException("CADM08_HOST_NOT_ALLOWLISTED", "Host is not on the endpoint allowlist");
        }
        try {
            InetAddress[] addrs = InetAddress.getAllByName(host);
            for (int i = 0; i < addrs.length; i++) {
                InetAddress a = addrs[i];
                if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress()
                        || a.isSiteLocalAddress() || a.isMulticastAddress()) {
                    throw new GuardException("CADM08_SSRF_BLOCKED",
                            "Resolved address is not permitted (SSRF guard)");
                }
            }
        } catch (GuardException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new GuardException("CADM08_HOST_RESOLVE", "Host could not be resolved safely");
        }
    }
}
