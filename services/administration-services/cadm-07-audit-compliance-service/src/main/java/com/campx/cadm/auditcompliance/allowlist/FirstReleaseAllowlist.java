package com.campx.cadm.auditcompliance.allowlist;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Owner-controlled V1 Audit &amp; Compliance allowlist ({@code CAMPX_CADM07_ALLOWLIST} / {@code -Dcampx.cadm07.allowlist}).
 * Empty by default: denies everyone until explicitly configured.
 * Eligible roles: R04, R05, R08, R10, R31 (feature keys still enforced via IAM).
 */
public final class FirstReleaseAllowlist {

    public static final String ENV_ALLOWLIST = "CAMPX_CADM07_ALLOWLIST";
    public static final String PROP_ALLOWLIST = "campx.cadm07.allowlist";

    private static final Set<String> SUPPORTED_V1_ROLES = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList("R04", "R05", "R08", "R10", "R31")));

    private static final Map<String, String> ROLE_ALIASES = new HashMap<String, String>();

    static {
        ROLE_ALIASES.put("R04", "R04");
        ROLE_ALIASES.put("COLLEGE_ADMIN", "R04");
        ROLE_ALIASES.put("R05", "R05");
        ROLE_ALIASES.put("PRINCIPAL", "R05");
        ROLE_ALIASES.put("R08", "R08");
        ROLE_ALIASES.put("HOD", "R08");
        ROLE_ALIASES.put("HEAD_OF_DEPARTMENT", "R08");
        ROLE_ALIASES.put("R10", "R10");
        ROLE_ALIASES.put("FACULTY", "R10");
        ROLE_ALIASES.put("R31", "R31");
        ROLE_ALIASES.put("REGISTRAR", "R31");
    }

    private static volatile String testOverrideAllowlist;

    private FirstReleaseAllowlist() {
    }

    public static void setTestOverrideAllowlist(String raw) {
        testOverrideAllowlist = raw;
    }

    public static void clearTestOverrideAllowlist() {
        testOverrideAllowlist = null;
    }

    public static String normalizeRoleCode(String role) {
        if (role == null) return "";
        String upper = role.trim().toUpperCase(Locale.ROOT);
        String mapped = ROLE_ALIASES.get(upper);
        return mapped != null ? mapped : upper;
    }

    public static Set<String> configuredAllowlist() {
        // Explicit test override (including "") wins over property/env so suites can force empty.
        if (testOverrideAllowlist != null) {
            return parseList(testOverrideAllowlist);
        }
        String raw = System.getProperty(PROP_ALLOWLIST);
        if (raw == null || raw.trim().isEmpty()) {
            raw = System.getenv(ENV_ALLOWLIST);
        }
        return parseList(raw);
    }

    public static Set<String> effectiveAllowlist() {
        Set<String> configured = configuredAllowlist();
        if (configured.isEmpty()) return Collections.emptySet();
        Set<String> out = new HashSet<String>();
        for (String r : configured) {
            if (SUPPORTED_V1_ROLES.contains(r)) {
                out.add(r);
            }
        }
        return Collections.unmodifiableSet(out);
    }

    public static boolean isAllowlistEmpty() {
        return effectiveAllowlist().isEmpty();
    }

    public static boolean isAllowed(String role) {
        if (isAllowlistEmpty()) return false;
        String code = normalizeRoleCode(role);
        return effectiveAllowlist().contains(code);
    }

    private static Set<String> parseList(String raw) {
        if (raw == null || raw.trim().isEmpty()) return Collections.emptySet();
        Set<String> out = new HashSet<String>();
        for (String part : raw.split(",")) {
            String code = normalizeRoleCode(part);
            if (!code.isEmpty()) out.add(code);
        }
        return Collections.unmodifiableSet(out);
    }
}