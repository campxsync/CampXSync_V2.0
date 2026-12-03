package com.campx.cadm.directory.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Offline vocabulary for {@code cadm04.*} keys. Runtime authorization uses {@code iam.has_permission}.
 */
public final class Cadm04PermissionMatrix {

    public static final String DIRECTORY_VIEW = "cadm04.directory.view";
    public static final String DETAIL_VIEW = "cadm04.detail.view";
    public static final String QUALITY_MANAGE = "cadm04.quality.manage";
    public static final String LINK_REQUEST = "cadm04.link.request";
    public static final String LINK_REVIEW = "cadm04.link.review";

    private static final Map<String, Set<String>> BY_ROLE = new HashMap<String, Set<String>>();

    static {
        BY_ROLE.put("COLLEGE_ADMIN", setOf(DIRECTORY_VIEW, DETAIL_VIEW, QUALITY_MANAGE, LINK_REQUEST, LINK_REVIEW));
        BY_ROLE.put("R04", BY_ROLE.get("COLLEGE_ADMIN"));

        BY_ROLE.put("PRINCIPAL", setOf(DIRECTORY_VIEW, DETAIL_VIEW));
        BY_ROLE.put("R05", BY_ROLE.get("PRINCIPAL"));

        BY_ROLE.put("HOD", setOf(DIRECTORY_VIEW, DETAIL_VIEW, QUALITY_MANAGE));
        BY_ROLE.put("R08", BY_ROLE.get("HOD"));

        BY_ROLE.put("REGISTRAR", setOf(DIRECTORY_VIEW, DETAIL_VIEW));
        BY_ROLE.put("R31", BY_ROLE.get("REGISTRAR"));

        BY_ROLE.put("FACULTY", setOf(DIRECTORY_VIEW));
        BY_ROLE.put("R10", BY_ROLE.get("FACULTY"));
    }

    private Cadm04PermissionMatrix() {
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
        return setOf(DIRECTORY_VIEW, DETAIL_VIEW, QUALITY_MANAGE, LINK_REQUEST, LINK_REVIEW);
    }

    private static String normalize(String role) {
        return role.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> setOf(String... keys) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(keys)));
    }
}
