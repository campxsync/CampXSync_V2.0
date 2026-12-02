package com.campx.cadm.access.workflow;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.access.ceiling.CeilingReader;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Pure workflow guard rails for CADM-03 mutations (unit-testable without PostgreSQL).
 */
public final class Cadm03RequestGuards {

    public static final String DUPLICATE_OPEN = "CADM03_DUPLICATE_REQUEST";
    public static final String SELF_ASSIGN = "CADM03_SELF_ASSIGN";
    public static final String CEILING = "CADM03_CEILING";
    public static final String ALLOWLIST_EMPTY = "CADM03_ALLOWLIST_EMPTY";
    public static final String ALLOWLIST_DENY = "CADM03_ALLOWLIST_DENY";
    public static final String LAST_ADMIN = "CADM03_LAST_ADMIN";
    public static final String SOD_VIOLATION = "CADM03_SOD_VIOLATION";

    private static final Set<String> OPEN_STATUSES = new HashSet<String>(Arrays.asList(
            "SUBMITTED", "VALIDATED", "AWAITING_APPROVAL", "APPROVED", "APPLYING", "ACTIVE", "UNCONFIRMED"));

    private Cadm03RequestGuards() {
    }

    public static Refusal checkSubmit(
            UUID actorId,
            UUID subjectUserId,
            UUID approverId,
            String roleCode,
            boolean openRequestExists) {
        if (actorId != null && actorId.equals(subjectUserId)) {
            return new Refusal(SELF_ASSIGN, "You cannot request a role assignment for yourself.");
        }
        Refusal sod = checkDistinctParties(actorId, subjectUserId, approverId);
        if (sod != null) return sod;
        if (FirstReleaseAllowlist.isAllowlistEmpty()) {
            return new Refusal(ALLOWLIST_EMPTY, "No roles are assignable until the release allowlist is configured.");
        }
        if (CeilingReader.isProhibitedAssignmentTarget(roleCode)) {
            return new Refusal(CEILING, "That role is outside the college-admin assignment ceiling.");
        }
        if (!FirstReleaseAllowlist.wouldPermitAssignment(roleCode)) {
            return new Refusal(ALLOWLIST_DENY, "That role is not enabled in the first release allowlist.");
        }
        if (openRequestExists) {
            return new Refusal(DUPLICATE_OPEN, "An open request already exists for this person, role, and scope.");
        }
        return null;
    }

    public static Refusal checkRevokeCollegeAdmin(String roleCode, int activeCollegeAdminCount) {
        String n = normalize(roleCode);
        if (!"COLLEGE_ADMIN".equals(n) && !"R04".equals(n)) {
            return null;
        }
        if (activeCollegeAdminCount <= 1) {
            return new Refusal(LAST_ADMIN, "You cannot revoke the last remaining active College Admin.");
        }
        return null;
    }

    public static Refusal checkApprove(UUID actorId, UUID requesterId, UUID subjectUserId) {
        Refusal sod = checkDistinctParties(requesterId, actorId, subjectUserId);
        if (sod != null) {
            return new Refusal(SOD_VIOLATION, "Approver must be distinct from requester and target.");
        }
        return null;
    }

    public static boolean isOpenStatus(String status) {
        if (status == null) return false;
        return OPEN_STATUSES.contains(status.trim().toUpperCase(Locale.ROOT));
    }

    private static Refusal checkDistinctParties(UUID requester, UUID approver, UUID subject) {
        if (requester != null && subject != null && requester.equals(subject)) {
            return new Refusal(SOD_VIOLATION, "Requester and target must be different people.");
        }
        if (requester != null && approver != null && requester.equals(approver)) {
            return new Refusal(SOD_VIOLATION, "Requester and approver must be different people.");
        }
        if (approver != null && subject != null && approver.equals(subject)) {
            return new Refusal(SOD_VIOLATION, "Approver and target must be different people.");
        }
        return null;
    }

    private static String normalize(String role) {
        return role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
    }

    public static final class Refusal {
        public final String code;
        public final String message;

        public Refusal(String code, String message) {
            this.code = code;
            this.message = message;
        }
    }
}