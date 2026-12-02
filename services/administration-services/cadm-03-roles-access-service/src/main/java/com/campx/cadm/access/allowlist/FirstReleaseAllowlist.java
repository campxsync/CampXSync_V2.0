package com.campx.cadm.access.allowlist;

import com.campx.cadm.access.ceiling.CeilingReader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Owner-controlled first-release assignable roles ({@code CAMPX_CADM03_ALLOWLIST}).
 * Default empty — intersected with ceiling hard prohibits (R01–R07, R27, R28, R37, R38).
 */
public final class FirstReleaseAllowlist {

    public static final String ENV_ALLOWLIST = "CAMPX_CADM03_ALLOWLIST";

    private static volatile String testOverrideAllowlist;

    private FirstReleaseAllowlist() {
    }

    /** Unit tests only — bypasses process env so CI/local shell env does not flake tests. */
    public static void setTestOverrideAllowlist(String raw) {
        testOverrideAllowlist = raw;
    }

    public static void clearTestOverrideAllowlist() {
        testOverrideAllowlist = null;
    }

    public static List<String> configuredRaw() {
        if (testOverrideAllowlist != null) {
            return parseList(testOverrideAllowlist);
        }
        String raw = System.getenv(ENV_ALLOWLIST);
        if (raw == null || raw.trim().isEmpty()) {
            raw = System.getProperty("campx.cadm03.allowlist", "");
        }
        return parseList(raw);
    }

    private static List<String> parseList(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String[] parts = raw.split("[,\\s;]+");
        List<String> out = new ArrayList<String>();
        for (String p : parts) {
            if (p != null && !p.trim().isEmpty()) {
                out.add(p.trim().toUpperCase(Locale.ROOT));
            }
        }
        return out;
    }

    /**
     * Effective allowlist = configured ∩ ¬prohibited. Hard-blocked roles never appear even if configured.
     */
    public static Set<String> effectiveAllowlist() {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        for (String code : configuredRaw()) {
            if (!CeilingReader.isProhibitedAssignmentTarget(code)) {
                out.add(code);
            }
        }
        return Collections.unmodifiableSet(out);
    }

    public static boolean isAllowlistEmpty() {
        return configuredRaw().isEmpty();
    }

    public static boolean wouldPermitAssignment(String targetRoleCode) {
        if (CeilingReader.isProhibitedAssignmentTarget(targetRoleCode)) {
            return false;
        }
        if (isAllowlistEmpty()) {
            return false;
        }
        String n = targetRoleCode == null ? "" : targetRoleCode.trim().toUpperCase(Locale.ROOT);
        return effectiveAllowlist().contains(n);
    }
}