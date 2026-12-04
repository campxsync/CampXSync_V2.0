package com.campx.cadm.resources.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Offline vocabulary for read-only {@code cadm05.*} keys (zero write keys in V1).
 * Runtime authorization uses {@code iam.has_permission}.
 */
public final class Cadm05PermissionMatrix {

    public static final String RESOURCES_VIEW = "cadm05.resources.view";
    public static final String DETAIL_VIEW = "cadm05.detail.view";

    private static final Map<String, Set<String>> BY_ROLE = new HashMap<String, Set<String>>();

    static {
        Set<String> readOnly = setOf(RESOURCES_VIEW, DETAIL_VIEW);
        BY_ROLE.put("COLLEGE_ADMIN", readOnly);
        BY_ROLE.put("R04", readOnly);
        BY_ROLE.put("PRINCIPAL", readOnly);
        BY_ROLE.put("R05", readOnly);
        BY_ROLE.put("HOD", readOnly);
        BY_ROLE.put("R08", readOnly);
        BY_ROLE.put("REGISTRAR", readOnly);
        BY_ROLE.put("R31", readOnly);
    }

    private Cadm05PermissionMatrix() {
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
        return setOf(RESOURCES_VIEW, DETAIL_VIEW);
    }

    private static String normalize(String role) {
        return role.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> setOf(String... keys) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(keys)));
    }
}
