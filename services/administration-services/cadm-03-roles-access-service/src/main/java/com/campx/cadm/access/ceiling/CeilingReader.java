package com.campx.cadm.access.ceiling;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Local RBAC v3.0 §21.1 college-admin prohibited targets (mirrors IADM-03 {@code GrantorCeiling.R04_PROHIBITED}).
 * Does not call IADM-03 HTTP endpoints (especially legacy V1.4 grant routes on :8101).
 */
public final class CeilingReader {

    private static final Set<String> R04_PROHIBITED = setOf(
            "SUPER_ADMIN", "R01", "SYSTEM_ADMIN", "R02", "INSTITUTION_ADMIN", "R03",
            "COLLEGE_ADMIN", "R04", "PRINCIPAL", "R05", "VICE_PRINCIPAL", "R06", "DEAN", "R07",
            "API_CLIENT", "R27", "AUDITOR", "R28", "EXTERNAL_VERIFIER", "R37",
            "IAM_OPERATOR", "R38", "IT_MANAGER", "R41");

    /** Platform / technical personas that must not use the CADM-03 desk. */
    private static final Set<String> PLATFORM_DESK_PROHIBITED = setOf(
            "SUPER_ADMIN", "R01", "SYSTEM_ADMIN", "R02", "INSTITUTION_ADMIN", "R03",
            "API_CLIENT", "R27", "AUDITOR", "R28", "IAM_OPERATOR", "R38", "EXTERNAL_VERIFIER", "R37");

    private CeilingReader() {
    }

    public static boolean isProhibitedAssignmentTarget(String roleCode) {
        if (roleCode == null) return true;
        return R04_PROHIBITED.contains(normalize(roleCode));
    }

    public static boolean isPlatformDeskProhibited(String roleCode) {
        if (roleCode == null) return true;
        return PLATFORM_DESK_PROHIBITED.contains(normalize(roleCode));
    }

    public static Set<String> prohibitedAssignmentTargets() {
        return R04_PROHIBITED;
    }

    public static String ceilingSourceNote() {
        return "RBAC v3.0 §21.1 R04_PROHIBITED encoded locally (no IADM-03 V1.4 grant route calls)";
    }

    private static String normalize(String role) {
        return role.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> setOf(String... keys) {
        Set<String> s = new HashSet<String>();
        for (String k : keys) {
            s.add(k);
        }
        return Collections.unmodifiableSet(s);
    }
}