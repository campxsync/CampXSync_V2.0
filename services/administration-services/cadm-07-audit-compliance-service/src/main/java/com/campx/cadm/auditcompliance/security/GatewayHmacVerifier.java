package com.campx.cadm.auditcompliance.security;

import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;
import com.sun.net.httpserver.HttpExchange;

import java.util.UUID;

public class GatewayHmacVerifier {
    private final boolean authEnabled;
    private final String internalSecret;
    private final long replayWindowSeconds;

    public GatewayHmacVerifier() {
        this.authEnabled = GatewayHmacSecurityConfig.isInternalAuthEnabled();
        this.internalSecret = this.authEnabled ? GatewayHmacSecurityConfig.getInternalSecret() : null;
        this.replayWindowSeconds = GatewayHmacSecurityConfig.getReplayWindowSeconds();
    }

    public static class VerificationResult {
        private final boolean success;
        private final int status;
        private final String errorCode;
        private final String message;
        private final String userId;
        private final String tenantId;
        private final String userRole;
        private final String collegeId;

        private VerificationResult(boolean success, int status, String errorCode, String message,
                                   String userId, String tenantId, String userRole, String collegeId) {
            this.success = success;
            this.status = status;
            this.errorCode = errorCode;
            this.message = message;
            this.userId = userId;
            this.tenantId = tenantId;
            this.userRole = userRole;
            this.collegeId = collegeId;
        }

        public static VerificationResult success(String userId, String tenantId, String userRole, String collegeId) {
            return new VerificationResult(true, 200, null, null, userId, tenantId, userRole, collegeId);
        }

        public static VerificationResult failure(int status, String code, String message) {
            return new VerificationResult(false, status, code, message, null, null, null, null);
        }

        public boolean isSuccess() { return success; }
        public int getStatus() { return status; }
        public String getErrorCode() { return errorCode; }
        public String getMessage() { return message; }
        public String getUserId() { return userId; }
        public String getTenantId() { return tenantId; }
        public String getUserRole() { return userRole; }
        public String getCollegeId() { return collegeId; }
    }

    public VerificationResult verify(HttpExchange exchange, String method, String path, byte[] bodyBytes) {
        String userId = exchange.getRequestHeaders().getFirst(GatewayHmacProtocol.HEADER_USER_ID);
        String tenantId = exchange.getRequestHeaders().getFirst(GatewayHmacProtocol.HEADER_TENANT_ID);
        String userRole = exchange.getRequestHeaders().getFirst(GatewayHmacProtocol.HEADER_USER_ROLE);
        String collegeId = exchange.getRequestHeaders().getFirst(GatewayHmacProtocol.HEADER_COLLEGE_ID);
        if (!authEnabled) {
            if (userId == null || userId.trim().isEmpty()) userId = UserSecurityContext.DEFAULT_PLATFORM_ADMIN_ID;
            return VerificationResult.success(userId, tenantId, userRole == null ? "COLLEGE_ADMIN" : userRole, collegeId);
        }

        String tsHeader = exchange.getRequestHeaders().getFirst(GatewayHmacProtocol.HEADER_TIMESTAMP);
        if (tsHeader == null || tsHeader.trim().isEmpty()) {
            return VerificationResult.failure(401, "CADM07_MISSING_INTERNAL_AUTH", "Missing required X-Gateway-Timestamp header");
        }
        long timestamp;
        try {
            timestamp = Long.parseLong(tsHeader.trim());
        } catch (NumberFormatException e) {
            return VerificationResult.failure(401, "CADM07_MISSING_INTERNAL_AUTH", "Invalid non-numeric X-Gateway-Timestamp header");
        }
        if (!GatewayHmacProtocol.isWithinReplayWindow(timestamp, replayWindowSeconds)) {
            return VerificationResult.failure(401, "CADM07_EXPIRED_INTERNAL_AUTH",
                    "Gateway request timestamp is outside acceptable replay window of " + replayWindowSeconds + " seconds");
        }
        String sigHeader = exchange.getRequestHeaders().getFirst(GatewayHmacProtocol.HEADER_SIGNATURE);
        if (sigHeader == null || sigHeader.trim().isEmpty()) {
            return VerificationResult.failure(401, "CADM07_MISSING_INTERNAL_AUTH", "Missing required X-Gateway-Signature header");
        }
        if (userId == null || userId.trim().isEmpty()) {
            return VerificationResult.failure(401, "CADM07_MISSING_INTERNAL_AUTH", "Missing required identity header X-User-Id");
        }
        String effectiveTenant = tenantId == null ? "" : tenantId.trim();
        try {
            UUID.fromString(userId.trim());
            if (!effectiveTenant.isEmpty()) UUID.fromString(effectiveTenant);
        } catch (IllegalArgumentException e) {
            return VerificationResult.failure(401, "CADM07_MISSING_INTERNAL_AUTH", "Identity headers must contain valid UUID strings");
        }
        String bodySha256 = GatewayHmacProtocol.sha256Hex(bodyBytes);
        String canonicalPayload = GatewayHmacProtocol.buildCanonicalPayload(
                tsHeader.trim(), method, path, userId.trim(), effectiveTenant, bodySha256);
        String expectedSignature = GatewayHmacProtocol.calculateHmac(canonicalPayload, internalSecret);
        if (!GatewayHmacProtocol.constantTimeEquals(expectedSignature, sigHeader.trim())) {
            return VerificationResult.failure(403, "CADM07_INVALID_INTERNAL_SIGNATURE",
                    "Cryptographic verification of gateway request signature failed");
        }
        if (collegeId != null && !collegeId.trim().isEmpty()) {
            try {
                UUID.fromString(collegeId.trim());
            } catch (IllegalArgumentException e) {
                return VerificationResult.failure(401, "CADM07_MISSING_INTERNAL_AUTH",
                        "Identity header X-College-Id must contain a valid UUID string");
            }
        }
        return VerificationResult.success(userId.trim(), tenantId != null ? tenantId.trim() : null,
                userRole != null ? userRole.trim() : "authenticated",
                collegeId != null ? collegeId.trim() : null);
    }
}