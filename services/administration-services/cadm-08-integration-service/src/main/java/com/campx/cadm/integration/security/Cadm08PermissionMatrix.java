package com.campx.cadm.integration.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Offline vocabulary for additive {@code cadm08.*} keys.
 * Owner Option A (Prompt 7): Principal (R05) gains narrow {@link #IMPORT} for course-catalogue
 * import only (not manage / connector). College Admin (R04) keeps manage for overview/status
 * but CADM-08 hides course-import start because ACD-01 requires {@code acd03.write}.
 * Head of Department (R08) has no CADM-08 access in V1 (college-only; Gateway does not forward department id).
 */
public final class Cadm08PermissionMatrix {

    public static final String VIEW = "cadm08.view";
    public static final String IMPORT = "cadm08.import";
    public static final String EXPORT = "cadm08.export";
    public static final String MANAGE = "cadm08.manage";
    public static final String HISTORY_VIEW_ALL = "cadm08.history.view.all";
    public static final String HISTORY_VIEW_OWN = "cadm08.history.view.own";
    public static final String CONNECTOR_MANAGE = "cadm08.connector.manage";

    /** Plain reason when R04 sees the course import but cannot start it. */
    public static final String MSG_COURSE_IMPORT_NEEDS_WRITE =
            "Starting this import needs course-write permission, which your role does not have.";

    private static final Map<String, Set<String>> BY_ROLE = new HashMap<String, Set<String>>();

    static {
        Set<String> adminKeys = setOf(
                VIEW, IMPORT, EXPORT, MANAGE, HISTORY_VIEW_ALL, HISTORY_VIEW_OWN, CONNECTOR_MANAGE);
        // Prompt 7 Option A: R05 view + history.own + narrow import (not manage / connector).
        Set<String> principalKeys = setOf(VIEW, IMPORT, HISTORY_VIEW_OWN);
        Set<String> registrarKeys = setOf(VIEW, IMPORT, HISTORY_VIEW_OWN);

        BY_ROLE.put("COLLEGE_ADMIN", adminKeys);
        BY_ROLE.put("R04", adminKeys);
        BY_ROLE.put("PRINCIPAL", principalKeys);
        BY_ROLE.put("R05", principalKeys);
        BY_ROLE.put("REGISTRAR", registrarKeys);
        BY_ROLE.put("R31", registrarKeys);
    }

    /** Course-catalogue import start is Principal (R05) only (owner Option A). */
    public static boolean canStartCourseCatalogueImport(String role) {
        String n = role == null ? "" : normalize(role);
        return "R05".equals(n) || "PRINCIPAL".equals(n);
    }

    private Cadm08PermissionMatrix() {
    }

    public static boolean allows(String role, String key) {
        if (role == null || key == null) return false;
        Set<String> keys = BY_ROLE.get(normalize(role));
        return keys != null && keys.contains(key);
    }

    public static Set<String> keysFor(String role) {
        if (role == null) return Collections.emptySet();
        Set<String> keys = BY_ROLE.get(normalize(role));
        return keys == null ? Collections.<String>emptySet() : Collections.unmodifiableSet(keys);
    }

    public static Set<String> allKeys() {
        return setOf(VIEW, IMPORT, EXPORT, MANAGE, HISTORY_VIEW_ALL, HISTORY_VIEW_OWN, CONNECTOR_MANAGE);
    }

    private static String normalize(String role) {
        return role.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> setOf(String... keys) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(keys)));
    }
}
