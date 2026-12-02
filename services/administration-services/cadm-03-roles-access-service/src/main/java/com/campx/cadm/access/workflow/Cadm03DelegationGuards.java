package com.campx.cadm.access.workflow;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.access.ceiling.CeilingReader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Option A Registrar delegation rules (US-034..038) — unit-testable without PostgreSQL.
 */
public final class Cadm03DelegationGuards {

    public static final int FIXED_VALIDITY_DAYS = 90;
    public static final String DELEGATION_MISSING = "CADM03_DELEGATION_REQUIRED";
    public static final String DELEGATION_EXPIRED = "CADM03_DELEGATION_EXPIRED";
    public static final String DELEGATION_REVOKED = "CADM03_DELEGATION_REVOKED";
    public static final String DELEGATION_ROLE_DENY = "CADM03_DELEGATION_ROLE_DENY";
    public static final String DELEGATION_SUBSET_INVALID = "CADM03_DELEGATION_SUBSET_INVALID";
    public static final String DELEGATION_REDELEGATE = "CADM03_NO_REDELEGATE";
    public static final String DELEGATION_REVOKE_SCOPE = "CADM03_DELEGATION_REVOKE_SCOPE";

    private Cadm03DelegationGuards() {
    }

    public static Refusal checkIssueRoleSubset(List<String> roleSubset) {
        if (roleSubset == null || roleSubset.isEmpty()) {
            return new Refusal(DELEGATION_SUBSET_INVALID,
                    "At least one assignable role must be named in the delegation.");
        }
        if (FirstReleaseAllowlist.isAllowlistEmpty()) {
            return new Refusal(Cadm03RequestGuards.ALLOWLIST_EMPTY,
                    "No roles are assignable until the release allowlist is configured.");
        }
        for (String code : roleSubset) {
            if (CeilingReader.isProhibitedAssignmentTarget(code)) {
                return new Refusal(Cadm03RequestGuards.CEILING,
                        "Delegation includes a role outside the college-admin assignment ceiling.");
            }
            if (!FirstReleaseAllowlist.wouldPermitAssignment(code)) {
                return new Refusal(Cadm03RequestGuards.ALLOWLIST_DENY,
                        "Delegation includes a role not enabled in the first release allowlist.");
            }
        }
        return null;
    }

    public static Refusal checkNoRedelegate(boolean actorMayDelegate) {
        if (!actorMayDelegate) {
            return new Refusal(DELEGATION_REDELEGATE,
                    "Only College Admin may issue delegations; re-delegation is not permitted.");
        }
        return null;
    }

    public static Refusal checkRegistrarAuthority(Map<String, Object> delegation,
                                                    String roleCode,
                                                    long epochMillis) {
        if (delegation == null || delegation.isEmpty()) {
            return new Refusal(DELEGATION_MISSING,
                    "No active delegation covers this assignment action.");
        }
        String status = String.valueOf(delegation.get("status"));
        if ("REVOKED".equalsIgnoreCase(status)) {
            return new Refusal(DELEGATION_REVOKED, "This delegation has been revoked.");
        }
        if (!isTemporalActive(delegation, epochMillis)) {
            return new Refusal(DELEGATION_EXPIRED, "This delegation has expired.");
        }
        if (!"ACTIVE".equalsIgnoreCase(status)) {
            return new Refusal(DELEGATION_EXPIRED, "This delegation is not active.");
        }
        if (!roleCovered(delegation, roleCode)) {
            return new Refusal(DELEGATION_ROLE_DENY,
                    "That role is outside your delegated assignment scope.");
        }
        return null;
    }

    public static Refusal checkRegistrarRevokeAssignment(UUID actorId,
                                                         UUID requesterId,
                                                         UUID delegationIdOnRequest,
                                                         UUID delegationDelegateId) {
        if (delegationIdOnRequest == null) {
            return new Refusal(DELEGATION_REVOKE_SCOPE,
                    "You may only revoke assignments made under your own delegation.");
        }
        if (delegationDelegateId == null || actorId == null || !actorId.equals(delegationDelegateId)) {
            return new Refusal(DELEGATION_REVOKE_SCOPE,
                    "You may only revoke assignments made under your own delegation.");
        }
        if (requesterId == null || !actorId.equals(requesterId)) {
            return new Refusal(DELEGATION_REVOKE_SCOPE,
                    "You may only revoke assignments that you requested under your delegation.");
        }
        return null;
    }

    public static boolean isTemporalActive(Map<String, Object> delegation, long epochMillis) {
        java.sql.Timestamp from = parseTimestamp(delegation.get("validFrom"));
        java.sql.Timestamp to = parseTimestamp(delegation.get("validTo"));
        if (to == null) return false;
        long t = epochMillis;
        if (from != null && t < from.getTime()) return false;
        return t < to.getTime();
    }

    private static java.sql.Timestamp parseTimestamp(Object raw) {
        if (raw == null) return null;
        String validTo = String.valueOf(raw);
        if (validTo.isEmpty() || "null".equals(validTo)) return null;
        try {
            return java.sql.Timestamp.from(java.time.OffsetDateTime.parse(validTo).toInstant());
        } catch (RuntimeException ex) {
            try {
                return java.sql.Timestamp.from(java.time.Instant.parse(validTo));
            } catch (RuntimeException ex2) {
                try {
                    String v = validTo.replace('T', ' ').replace("Z", "");
                    if (v.length() > 19) v = v.substring(0, 19);
                    return java.sql.Timestamp.valueOf(v);
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    public static boolean roleCovered(Map<String, Object> delegation, String roleCode) {
        if (roleCode == null) return false;
        String n = roleCode.trim().toUpperCase(Locale.ROOT);
        Object raw = delegation.get("roleSubset");
        if (raw instanceof List) {
            for (Object item : (List<Object>) raw) {
                if (item != null && n.equals(String.valueOf(item).trim().toUpperCase(Locale.ROOT))) {
                    return true;
                }
            }
        } else if (raw instanceof String) {
            String s = (String) raw;
            return s.toUpperCase(Locale.ROOT).contains("\"" + n + "\"");
        }
        return false;
    }

    public static List<String> normalizeRoleList(List<String> roles) {
        List<String> out = new ArrayList<String>();
        if (roles == null) return out;
        for (String r : roles) {
            if (r != null && !r.trim().isEmpty()) {
                out.add(r.trim().toUpperCase(Locale.ROOT));
            }
        }
        return out;
    }

    public static final class Refusal {
        public final String code;
        public final String message;

        public Refusal(String code, String message) {
            this.code = code;
            this.message = message;
        }
    }
}