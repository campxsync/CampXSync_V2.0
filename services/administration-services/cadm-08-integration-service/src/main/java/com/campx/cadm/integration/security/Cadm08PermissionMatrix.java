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
 * Matrix §9: College Admin (R04) manage college; Principal (R05) view; Registrar (R31) view/import where assigned.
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

    private static final Map<String, Set<String>> BY_ROLE = new HashMap<String, Set<String>>();

    static {
        Set<String> adminKeys = setOf(
                VIEW, IMPORT, EXPORT, MANAGE, HISTORY_VIEW_ALL, HISTORY_VIEW_OWN, CONNECTOR_MANAGE);
        Set<String> principalKeys = setOf(VIEW, HISTORY_VIEW_OWN);
        Set<String> registrarKeys = setOf(VIEW, IMPORT, HISTORY_VIEW_OWN);

        BY_ROLE.put("COLLEGE_ADMIN", adminKeys);
        BY_ROLE.put("R04", adminKeys);
        BY_ROLE.put("PRINCIPAL", principalKeys);
        BY_ROLE.put("R05", principalKeys);
        BY_ROLE.put("REGISTRAR", registrarKeys);
        BY_ROLE.put("R31", registrarKeys);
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
