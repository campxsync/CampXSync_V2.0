package com.campx.cadm.users.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Offline vocabulary / expected holders for {@code cadm02.*} keys (US-009).
 * Runtime authorization must use {@code iam.has_permission} (DB grants), not this map.
 * Matrix letters A/AS are not keys. R03 and R28 receive no CADM-02 keys.
 */
public final class Cadm02PermissionMatrix {

    public static final String USERS_VIEW = "cadm02.users.view";
    public static final String USERS_MANAGE = "cadm02.users.manage";
    public static final String HISTORY_VIEW = "cadm02.history.view";

    private static final Map<String, Set<String>> BY_ROLE = new HashMap<String, Set<String>>();

    static {
        BY_ROLE.put("COLLEGE_ADMIN", setOf(USERS_VIEW, USERS_MANAGE, HISTORY_VIEW));
        BY_ROLE.put("R04", BY_ROLE.get("COLLEGE_ADMIN"));

        BY_ROLE.put("PRINCIPAL", setOf(USERS_VIEW));
        BY_ROLE.put("R05", BY_ROLE.get("PRINCIPAL"));

        BY_ROLE.put("HOD", setOf(USERS_VIEW));
        BY_ROLE.put("R08", BY_ROLE.get("HOD"));

        BY_ROLE.put("REGISTRAR", setOf(USERS_VIEW));
        BY_ROLE.put("R31", BY_ROLE.get("REGISTRAR"));
        // R03 / R28 intentionally absent — no CADM-02 keys
    }

    private Cadm02PermissionMatrix() {
    }

    public static boolean allows(String role, String key) {
        if (role == null || key == null) return false;
        Set<String> keys = BY_ROLE.get(normalize(role));
        return keys != null && keys.contains(key);
    }

    public static boolean canManage(String role) {
        return allows(role, USERS_MANAGE);
    }

    public static boolean canView(String role) {
        return allows(role, USERS_VIEW);
    }

    public static boolean canViewHistory(String role) {
        return allows(role, HISTORY_VIEW);
    }

    /** R08 view is limited to authorised categories (enforced in list filters later). */
    public static boolean isLimitedViewActor(String role) {
        String n = normalize(role);
        return "HOD".equals(n) || "R08".equals(n);
    }

    public static boolean isReadOnlyActor(String role) {
        return canView(role) && !canManage(role);
    }

    public static Set<String> keysFor(String role) {
        Set<String> keys = BY_ROLE.get(normalize(role));
        return keys == null ? Collections.<String>emptySet() : Collections.unmodifiableSet(keys);
    }

    public static Set<String> allKeys() {
        return setOf(USERS_VIEW, USERS_MANAGE, HISTORY_VIEW);
    }

    private static String normalize(String role) {
        return role.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> setOf(String... keys) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(keys)));
    }
}
