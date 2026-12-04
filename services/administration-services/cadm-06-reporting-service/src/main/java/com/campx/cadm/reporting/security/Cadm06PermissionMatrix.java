package com.campx.cadm.reporting.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Offline vocabulary for additive {@code cadm06.*} keys (US-004).
 * Runtime authorization uses {@code iam.has_permission}.
 */
public final class Cadm06PermissionMatrix {

    public static final String VIEW = "cadm06.view";
    public static final String RUN = "cadm06.run";
    public static final String EXPORT = "cadm06.export";
    public static final String MANAGE_COLLEGE_SETTINGS = "cadm06.manage-college-settings";
    public static final String VIEW_HISTORY_ALL = "cadm06.view-history-all";
    public static final String VIEW_HISTORY_OWN = "cadm06.view-history-own";

    private static final Map<String, Set<String>> BY_ROLE = new HashMap<String, Set<String>>();

    static {
        Set<String> adminKeys = setOf(
                VIEW, RUN, EXPORT, MANAGE_COLLEGE_SETTINGS, VIEW_HISTORY_ALL, VIEW_HISTORY_OWN);
        Set<String> viewerKeys = setOf(VIEW, RUN, EXPORT, VIEW_HISTORY_OWN);

        BY_ROLE.put("COLLEGE_ADMIN", adminKeys);
        BY_ROLE.put("R04", adminKeys);
        BY_ROLE.put("PRINCIPAL", viewerKeys);
        BY_ROLE.put("R05", viewerKeys);
        BY_ROLE.put("HOD", viewerKeys);
        BY_ROLE.put("R08", viewerKeys);
        BY_ROLE.put("REGISTRAR", viewerKeys);
        BY_ROLE.put("R31", viewerKeys);
    }

    private Cadm06PermissionMatrix() {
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
        return setOf(VIEW, RUN, EXPORT, MANAGE_COLLEGE_SETTINGS, VIEW_HISTORY_ALL, VIEW_HISTORY_OWN);
    }

    private static String normalize(String role) {
        return role.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> setOf(String... keys) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(keys)));
    }
}
