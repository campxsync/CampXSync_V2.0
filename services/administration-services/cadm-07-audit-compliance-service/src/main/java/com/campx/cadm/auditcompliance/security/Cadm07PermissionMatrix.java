package com.campx.cadm.auditcompliance.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Offline vocabulary for additive {@code cadm07.*} keys.
 * Runtime authorization uses {@code iam.has_permission} when enabled.
 * Owner RBAC: R05 Principal excluded from history/search/checklist; R10 Faculty own-history + assignment gates.
 */
public final class Cadm07PermissionMatrix {

    public static final String VIEW = "cadm07.view";
    public static final String SEARCH = "cadm07.search";
    public static final String CHECKLIST_VIEW = "cadm07.checklist.view";
    public static final String HISTORY_VIEW_ALL = "cadm07.history.view-all";
    public static final String HISTORY_VIEW_OWN = "cadm07.history.view-own";
    public static final String EVIDENCE_SUBMIT = "cadm07.evidence.submit";
    public static final String EVIDENCE_REVIEW = "cadm07.evidence.review";
    public static final String EVIDENCE_APPROVE = "cadm07.evidence.approve";
    public static final String EVIDENCE_DOWNLOAD = "cadm07.evidence.download";
    public static final String EVIDENCE_EXPORT = "cadm07.evidence.export";
    public static final String REMEDIATION_CREATE = "cadm07.remediation.create";
    public static final String REMEDIATION_ASSIGN = "cadm07.remediation.assign";
    public static final String REMEDIATION_CLOSE = "cadm07.remediation.close";
    public static final String NOTES_READ = "cadm07.notes.read";
    public static final String NOTES_WRITE = "cadm07.notes.write";
    public static final String AUTHORITY_MANAGE = "cadm07.authority.manage";

    private static final Map<String, Set<String>> BY_ROLE = new HashMap<String, Set<String>>();

    static {
        Set<String> adminKeys = setOf(
                VIEW, SEARCH, CHECKLIST_VIEW, HISTORY_VIEW_ALL, HISTORY_VIEW_OWN,
                EVIDENCE_SUBMIT, EVIDENCE_REVIEW, EVIDENCE_APPROVE, EVIDENCE_DOWNLOAD, EVIDENCE_EXPORT,
                REMEDIATION_CREATE, REMEDIATION_ASSIGN, REMEDIATION_CLOSE,
                NOTES_READ, NOTES_WRITE, AUTHORITY_MANAGE);
        Set<String> registrarKeys = adminKeys;
        Set<String> principalKeys = setOf(VIEW);
        Set<String> hodKeys = setOf(VIEW, HISTORY_VIEW_OWN, EVIDENCE_DOWNLOAD, EVIDENCE_EXPORT);
        Set<String> facultyKeys = setOf(VIEW, HISTORY_VIEW_OWN, EVIDENCE_REVIEW, EVIDENCE_DOWNLOAD, NOTES_READ, NOTES_WRITE);

        BY_ROLE.put("COLLEGE_ADMIN", adminKeys);
        BY_ROLE.put("R04", adminKeys);
        BY_ROLE.put("REGISTRAR", registrarKeys);
        BY_ROLE.put("R31", registrarKeys);
        BY_ROLE.put("PRINCIPAL", principalKeys);
        BY_ROLE.put("R05", principalKeys);
        BY_ROLE.put("HOD", hodKeys);
        BY_ROLE.put("R08", hodKeys);
        BY_ROLE.put("FACULTY", facultyKeys);
        BY_ROLE.put("R10", facultyKeys);
    }

    private Cadm07PermissionMatrix() {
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
        return setOf(
                VIEW, SEARCH, CHECKLIST_VIEW, HISTORY_VIEW_ALL, HISTORY_VIEW_OWN,
                EVIDENCE_SUBMIT, EVIDENCE_REVIEW, EVIDENCE_APPROVE, EVIDENCE_DOWNLOAD, EVIDENCE_EXPORT,
                REMEDIATION_CREATE, REMEDIATION_ASSIGN, REMEDIATION_CLOSE,
                NOTES_READ, NOTES_WRITE, AUTHORITY_MANAGE);
    }

    private static String normalize(String role) {
        return role.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> setOf(String... keys) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(keys)));
    }
}
