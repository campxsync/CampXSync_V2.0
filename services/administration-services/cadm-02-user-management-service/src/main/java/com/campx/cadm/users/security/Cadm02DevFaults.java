package com.campx.cadm.users.security;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * CADM-02-US-031 DEV-only fault switch (query {@code fault=...}).
 * Never used in production paths; triggers Panel 8 states without touching production data.
 */
public final class Cadm02DevFaults {

    public static final String HANDOVER_ABSENT = "handover-absent";
    public static final String WRONG_COLLEGE = "wrong-college";
    public static final String REVOKED = "revoked";
    public static final String EMPTY = "empty";
    public static final String NO_CATEGORIES = "no-categories";
    public static final String AUTH_UNAVAILABLE = "auth-unavailable";
    public static final String AUDIT_UNAVAILABLE = "audit-unavailable";
    public static final String NETWORK = "network";
    public static final String SERVICE = "service";

    public static final String COPY_HANDOVER = "College handover is not complete for this institution";
    public static final String COPY_WRONG_COLLEGE = "This account is outside your college scope";
    public static final String COPY_REVOKED = "Your authority for this action was withdrawn";
    public static final String COPY_LIMITED = "You can only manage users in your authorised categories";
    public static final String COPY_READONLY = "Actions unavailable in read-only mode";
    public static final String COPY_AUTH_UNAVAILABLE =
            "Sign-in services are temporarily unavailable. Try again shortly.";
    public static final String COPY_AUDIT_UNAVAILABLE =
            "Audit services are temporarily unavailable. Try again shortly.";
    public static final String COPY_NETWORK =
            "User administration is temporarily unavailable. Try again shortly.";
    public static final String COPY_NO_CATEGORIES =
            "No authorised categories are available for this view.";
    public static final String COPY_EMPTY =
            "No authorised staff or faculty accounts are in scope yet.";

    private Cadm02DevFaults() {
    }

    public static String normalize(String fault) {
        if (fault == null) return "";
        return fault.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isBlank(String fault) {
        return normalize(fault).isEmpty();
    }

    /** Hard-fail faults that abort the request with a safe error. */
    public static FaultError hardError(String fault) {
        String f = normalize(fault);
        if (HANDOVER_ABSENT.equals(f)) {
            return new FaultError(403, "CADM02_HANDOVER_REQUIRED", COPY_HANDOVER);
        }
        if (WRONG_COLLEGE.equals(f)) {
            return new FaultError(403, "CADM02_SCOPE_VIOLATION", COPY_WRONG_COLLEGE);
        }
        if (REVOKED.equals(f)) {
            return new FaultError(403, "CADM02_AUTHORITY_REVOKED", COPY_REVOKED);
        }
        if (AUTH_UNAVAILABLE.equals(f)) {
            return new FaultError(503, "CADM02_AUTH_UNAVAILABLE", COPY_AUTH_UNAVAILABLE);
        }
        if (AUDIT_UNAVAILABLE.equals(f)) {
            return new FaultError(503, "CADM02_AUDIT_UNAVAILABLE", COPY_AUDIT_UNAVAILABLE);
        }
        if (NETWORK.equals(f) || SERVICE.equals(f)) {
            return new FaultError(503, "CADM02_SERVICE_UNAVAILABLE", COPY_NETWORK);
        }
        return null;
    }

    /** Soft faults that return a successful payload shaped for empty / category states. */
    public static Map<String, Object> softListPayload(String fault, Map<String, Object> base) {
        String f = normalize(fault);
        if (!EMPTY.equals(f) && !NO_CATEGORIES.equals(f)) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        if (base != null) {
            out.putAll(base);
        }
        out.put("items", new ArrayList<Object>());
        out.put("itemCount", Integer.valueOf(0));
        out.put("demoFault", f);
        if (NO_CATEGORIES.equals(f)) {
            out.put("emptyReason", "NO_AUTHORISED_CATEGORIES");
            out.put("emptyDetail", COPY_NO_CATEGORIES);
        } else {
            out.put("emptyReason", "VALID_EMPTY");
            out.put("emptyDetail", COPY_EMPTY);
        }
        return out;
    }

    public static Map<String, Object> softHistoryPayload(String fault, Map<String, Object> base) {
        String f = normalize(fault);
        if (!EMPTY.equals(f)) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        if (base != null) {
            out.putAll(base);
        }
        out.put("items", Collections.emptyList());
        out.put("demoFault", f);
        out.put("emptyDetail", "No history rows in scope yet.");
        return out;
    }

    public static final class FaultError {
        public final int status;
        public final String errorCode;
        public final String detail;

        public FaultError(int status, String errorCode, String detail) {
            this.status = status;
            this.errorCode = errorCode;
            this.detail = detail;
        }
    }
}
