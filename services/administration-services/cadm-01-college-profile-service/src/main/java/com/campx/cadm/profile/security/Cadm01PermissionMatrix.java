package com.campx.cadm.profile.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * CADM-01-US-005 permission vocabulary.
 * Plain language: which CADM-01 keys each role may hold.
 * Holding manage never authorises an edit by itself — IADM delegation still required.
 */
public final class Cadm01PermissionMatrix {

    public static final String PROFILE_VIEW = "cadm01.profile.view";
    public static final String PROFILE_MANAGE = "cadm01.profile.manage";
    public static final String CONFIG_VIEW = "cadm01.config.view";
    public static final String CONFIG_MANAGE = "cadm01.config.manage";
    public static final String HISTORY_VIEW = "cadm01.history.view";

    private static final Map<String, Set<String>> BY_ROLE = new HashMap<String, Set<String>>();

    static {
        BY_ROLE.put("COLLEGE_ADMIN", setOf(
                PROFILE_VIEW, PROFILE_MANAGE, CONFIG_VIEW, CONFIG_MANAGE, HISTORY_VIEW));
        BY_ROLE.put("R04", BY_ROLE.get("COLLEGE_ADMIN"));
        BY_ROLE.put("PRINCIPAL", setOf(PROFILE_VIEW, CONFIG_VIEW));
        BY_ROLE.put("R05", BY_ROLE.get("PRINCIPAL"));
        BY_ROLE.put("REGISTRAR", setOf(PROFILE_VIEW, CONFIG_VIEW));
        BY_ROLE.put("R31", BY_ROLE.get("REGISTRAR"));
        BY_ROLE.put("INSTITUTION_ADMIN", setOf(PROFILE_VIEW, CONFIG_VIEW));
        BY_ROLE.put("R03", BY_ROLE.get("INSTITUTION_ADMIN"));
    }

    private Cadm01PermissionMatrix() {
    }

    public static boolean allows(String role, String key) {
        if (role == null || key == null) {
            return false;
        }
        Set<String> keys = BY_ROLE.get(normalize(role));
        return keys != null && keys.contains(key);
    }

    public static boolean canViewHistory(String role) {
        return allows(role, HISTORY_VIEW);
    }

    public static boolean isReadOnlyActor(String role) {
        String n = normalize(role);
        return "PRINCIPAL".equals(n) || "REGISTRAR".equals(n) || "INSTITUTION_ADMIN".equals(n)
                || "R05".equals(n) || "R31".equals(n) || "R03".equals(n);
    }

    public static Set<String> keysFor(String role) {
        Set<String> keys = BY_ROLE.get(normalize(role));
        return keys == null ? Collections.<String>emptySet() : Collections.unmodifiableSet(keys);
    }

    private static String normalize(String role) {
        return role.trim().toUpperCase();
    }

    private static Set<String> setOf(String... keys) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(keys)));
    }
}
