package com.campx.cadm.users.security;

import com.campx.cadm.users.model.UserProfileRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * CADM-02-US-026 guard rails for account lifecycle actions (used by US-023/024).
 */
public final class AccountActionGuardrails {

    public static final String SELF = "CADM02_GUARD_SELF";
    public static final String LAST_ADMIN = "CADM02_GUARD_LAST_ADMIN";
    public static final String CEILING = "CADM02_GUARD_CEILING";
    public static final String OTHER_COLLEGE = "CADM02_GUARD_OTHER_COLLEGE";
    public static final String PEER_ADMIN = "CADM02_GUARD_PEER_ADMIN";
    public static final String NOT_FOUND = "CADM02_GUARD_TARGET_NOT_FOUND";

    private static final Set<String> CEILING_ROLES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "R01", "R02", "R03",
            "PLATFORM_ADMIN", "PLATFORMADMIN",
            "INSTITUTION_ADMIN", "INSTITUTE_ADMIN", "INSTITUTIONADMIN"
    )));

    private static final Set<String> COLLEGE_ADMIN_ROLES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "R04", "COLLEGE_ADMIN", "COLLEGEADMIN"
    )));

    private AccountActionGuardrails() {
    }

    public static final class Refusal {
        public final String errorCode;
        public final String detail;

        public Refusal(String errorCode, String detail) {
            this.errorCode = errorCode;
            this.detail = detail;
        }
    }

    public static Refusal evaluate(
            CollegeScopeGuard.Scope actor,
            UserProfileRecord target,
            List<String> targetRoleCodes,
            int activeCollegeAdminCount) {
        if (actor == null || actor.userId == null) {
            return new Refusal(CEILING, "Verified actor identity is required.");
        }
        if (target == null) {
            return new Refusal(NOT_FOUND, "That account is not in your college scope.");
        }
        if (actor.collegeId != null && target.collegeId != null && !actor.collegeId.equals(target.collegeId)) {
            return new Refusal(OTHER_COLLEGE, "You cannot act on accounts outside your college.");
        }
        if (actor.userId.equals(target.id)) {
            return new Refusal(SELF, "You cannot deactivate or change your own account.");
        }
        List<String> roles = targetRoleCodes == null ? Collections.<String>emptyList() : targetRoleCodes;
        for (String code : roles) {
            String n = normalize(code);
            if (CEILING_ROLES.contains(n)) {
                return new Refusal(CEILING,
                        "You cannot act on accounts at or above the college-admin authority ceiling.");
            }
        }
        boolean targetIsCollegeAdmin = false;
        for (String code : roles) {
            if (COLLEGE_ADMIN_ROLES.contains(normalize(code))) {
                targetIsCollegeAdmin = true;
                break;
            }
        }
        if (targetIsCollegeAdmin) {
            if (activeCollegeAdminCount <= 1) {
                return new Refusal(LAST_ADMIN, "You cannot act on the last remaining active College Admin.");
            }
            // DEFAULT OWNER-OPEN: R04 cannot deactivate another College Admin.
            return new Refusal(PEER_ADMIN, "You cannot deactivate another College Admin.");
        }
        return null;
    }

    public static List<String> loadRoleCodes(Connection conn, UUID userId) throws SQLException {
        List<String> codes = new ArrayList<String>();
        if (userId == null) return codes;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT coalesce(r.code, r.name) FROM iam.role_assignments ra "
                        + "INNER JOIN iam.roles r ON r.id = ra.role_id "
                        + "WHERE ra.user_id = ? AND ra.deleted_at IS NULL "
                        + "AND (ra.valid_to IS NULL OR ra.valid_to > now())")) {
            ps.setObject(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String code = rs.getString(1);
                    if (code != null && !code.trim().isEmpty()) {
                        codes.add(code.trim());
                    }
                }
            }
        }
        return codes;
    }

    public static int countActiveCollegeAdmins(Connection conn, UUID tenantId, UUID collegeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT count(DISTINCT up.id) FROM iam.user_profiles up "
                        + "INNER JOIN iam.role_assignments ra ON ra.user_id = up.id AND ra.deleted_at IS NULL "
                        + "AND (ra.valid_to IS NULL OR ra.valid_to > now()) "
                        + "INNER JOIN iam.roles r ON r.id = ra.role_id "
                        + "WHERE up.tenant_id = ? AND up.college_id = ? AND up.deleted_at IS NULL "
                        + "AND upper(coalesce(up.status, 'ACTIVE')) = 'ACTIVE' "
                        + "AND upper(coalesce(r.code, r.name)) IN ('R04','COLLEGE_ADMIN','COLLEGEADMIN')")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    private static String normalize(String code) {
        if (code == null) return "";
        return code.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
    }
}
