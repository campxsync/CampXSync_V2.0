package com.campx.academic.timetable.security;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Empty-by-default allowlist route guard for CADM-09 Timetable Management.
 * Mirrors the CADM-05/06/08 FirstReleaseAllowlist pattern so unapproved roles
 * (including Faculty R10 write-own and parked R07/R08/R09) are blocked in front
 * of existing acd09.* IAM grants without modifying IAM data.
 */
public class FirstReleaseAllowlist {

    public static final String ENV_ALLOWLIST = "CAMPX_CADM09_ALLOWLIST";
    public static final String PROP_ALLOWLIST = "campx.cadm09.allowlist";
    public static final String PROP_ENFORCED = "campx.cadm09.allowlist.enforced";

    private final Set<String> allowedRoles;
    private final boolean enforced;

    public FirstReleaseAllowlist() {
        this(parseCsv(resolveRawAllowlist()), resolveEnforced());
    }

    public FirstReleaseAllowlist(Set<String> allowedRoles, boolean enforced) {
        Set<String> normalized = new HashSet<>();
        if (allowedRoles != null) {
            for (String r : allowedRoles) {
                if (r != null && !r.trim().isEmpty()) {
                    normalized.add(r.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        this.allowedRoles = Collections.unmodifiableSet(normalized);
        this.enforced = enforced;
    }

    public boolean isEnforced() {
        return enforced;
    }

    public Set<String> getAllowedRoles() {
        return allowedRoles;
    }

    public boolean isAllowed(String role) {
        if (!enforced) {
            return true;
        }
        if (role == null || role.trim().isEmpty() || allowedRoles.isEmpty()) {
            return false;
        }
        return allowedRoles.contains(role.trim().toUpperCase(Locale.ROOT));
    }

    private static String resolveRawAllowlist() {
        String prop = System.getProperty(PROP_ALLOWLIST);
        if (prop != null) {
            return prop;
        }
        String env = System.getenv(ENV_ALLOWLIST);
        return env != null ? env : "";
    }

    private static boolean resolveEnforced() {
        String prop = System.getProperty(PROP_ENFORCED);
        if (prop != null) {
            return Boolean.parseBoolean(prop.trim());
        }
        String env = System.getenv("CAMPX_CADM09_ALLOWLIST_ENFORCED");
        if (env != null && !env.trim().isEmpty()) {
            return Boolean.parseBoolean(env.trim());
        }
        return false;
    }

    public static Set<String> parseCsv(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> set = new HashSet<>();
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                set.add(trimmed.toUpperCase(Locale.ROOT));
            }
        }
        return set;
    }
}
