package com.campx.cadm.access.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Offline vocabulary for {@code cadm03.*} keys. Runtime authorization uses {@code iam.has_permission}.
 */
public final class Cadm03PermissionMatrix {

    public static final String ACCESS_VIEW = "cadm03.access.view";
    public static final String REQUEST_SUBMIT = "cadm03.request.submit";
    public static final String REQUEST_APPROVE = "cadm03.request.approve";
    public static final String ASSIGN_APPLY = "cadm03.assign.apply";
    public static final String ASSIGN_REVOKE = "cadm03.assign.revoke";
    public static final String DELEGATE_MANAGE = "cadm03.delegate.manage";

    private static final Map<String, Set<String>> BY_ROLE = new HashMap<String, Set<String>>();

    static {
        BY_ROLE.put("COLLEGE_ADMIN", setOf(ACCESS_VIEW, REQUEST_SUBMIT, ASSIGN_APPLY, ASSIGN_REVOKE, DELEGATE_MANAGE));
        BY_ROLE.put("R04", BY_ROLE.get("COLLEGE_ADMIN"));

        BY_ROLE.put("PRINCIPAL", setOf(ACCESS_VIEW, REQUEST_APPROVE));
        BY_ROLE.put("R05", BY_ROLE.get("PRINCIPAL"));

        BY_ROLE.put("REGISTRAR", setOf(ACCESS_VIEW, REQUEST_SUBMIT, ASSIGN_APPLY, ASSIGN_REVOKE));
        BY_ROLE.put("R31", BY_ROLE.get("REGISTRAR"));
        // R08 HOD — no CADM-03 keys; R03 / R28 — no keys
    }

    private Cadm03PermissionMatrix() {
    }

    public static boolean allows(String role, String key) {
        if (role == null || key == null) return false;
        Set<String> keys = BY_ROLE.get(normalize(role));
        return keys != null && keys.contains(key);
    }

    public static boolean canView(String role) {
        return allows(role, ACCESS_VIEW);
    }

    public static Set<String> keysFor(String role) {
        Set<String> keys = BY_ROLE.get(normalize(role));
        return keys == null ? Collections.<String>emptySet() : Collections.unmodifiableSet(keys);
    }

    public static Set<String> allKeys() {
        return setOf(ACCESS_VIEW, REQUEST_SUBMIT, REQUEST_APPROVE, ASSIGN_APPLY, ASSIGN_REVOKE, DELEGATE_MANAGE);
    }

    private static String normalize(String role) {
        return role.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> setOf(String... keys) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(keys)));
    }
}