package com.campx.hrm.recruitment.engine;

import com.campx.hrm.recruitment.security.Hrm06SecurityContext;
import com.campx.hrm.recruitment.security.SecurityMasker;
import com.campx.hrm.recruitment.util.ProblemJson;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure domain logic for HRM-06:
 * 1. Application State x Role x Guard transition matrix (Blueprint V1.1 §5.1, US-017)
 * 2. Selection quorum & merit gate (HRM06-OD-11, US-020)
 * 3. Role-based API response masking across sensitivity tiers R1-R4 (Blueprint V1.1 §7, US-031)
 */
public final class Hrm06StateMachine {

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = new HashMap<String, Set<String>>();

    static {
        ALLOWED_TRANSITIONS.put("APPLIED", setOf("SCREENING", "SHORTLISTED", "REJECTED", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("SCREENING", setOf("SHORTLISTED", "REJECTED", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("SHORTLISTED", setOf("INTERVIEWING", "REJECTED", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("INTERVIEWING", setOf("SELECTED_PENDING_APPROVAL", "WAITLISTED", "ON_HOLD", "REJECTED", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("WAITLISTED", setOf("SELECTED_PENDING_APPROVAL", "REJECTED", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("ON_HOLD", setOf("SELECTED_PENDING_APPROVAL", "REJECTED", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("SELECTED_PENDING_APPROVAL", setOf("OFFER_EXTENDED", "REJECTED", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("OFFER_EXTENDED", setOf("OFFER_ACCEPTED", "OFFER_DECLINED", "OFFER_EXPIRED", "OFFER_WITHDRAWN", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("OFFER_ACCEPTED", setOf("ONBOARDING_IN_PROGRESS", "OFFER_WITHDRAWN", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("ONBOARDING_IN_PROGRESS", setOf("HANDOFF_PARTIAL_FAILED", "HIRED_HANDED_OFF", "BGV_FAILED", "NO_SHOW", "WITHDRAWN"));
        ALLOWED_TRANSITIONS.put("HANDOFF_PARTIAL_FAILED", setOf("HIRED_HANDED_OFF"));
    }

    private Hrm06StateMachine() {}

    public static void validateTransition(String fromStage, String toStage, Hrm06SecurityContext ctx, String reasonCode) {
        if (fromStage == null || toStage == null) {
            throw new ProblemJson.ApiException(422, "HRM06_INVALID_STAGE", "Unprocessable Entity", "Stage is required.");
        }
        Set<String> allowed = ALLOWED_TRANSITIONS.get(fromStage.toUpperCase());
        if (allowed == null || !allowed.contains(toStage.toUpperCase())) {
            throw new ProblemJson.ApiException(422, "HRM06_INVALID_TRANSITION", "Unprocessable Entity",
                    "Transition from " + fromStage + " to " + toStage + " is not permitted (no stage skipping).");
        }
        String to = toStage.toUpperCase();
        if ("REJECTED".equals(to) && (reasonCode == null || reasonCode.trim().isEmpty())) {
            throw new ProblemJson.ApiException(422, "HRM06_REASON_REQUIRED", "Unprocessable Entity",
                    "Mandatory reasonCode is required when transitioning to REJECTED.");
        }
        if (ctx.isCollegeAdmin() || ctx.isAuditor() || ctx.isPublicCareers()) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden",
                    "Role " + ctx.getRoleCode() + " cannot mutate application stage.");
        }
        if (ctx.isHod() && !("SCREENING".equals(to) || "SHORTLISTED".equals(to) || "REJECTED".equals(to))) {
            throw new ProblemJson.ApiException(403, "HRM06_HOD_SCOPE_FORBIDDEN", "Forbidden",
                    "HOD (R08) is limited to departmental screening/shortlisting (RV) only.");
        }
    }

    /**
     * Selection Quorum & Merit Gate (HRM06-OD-11, US-020):
     * - 100% assigned panelists submitted (or quorum >= 2 when panel size >= 2)
     * - Majority HIRE or STRONG_HIRE
     * - Zero unresolved NO_HIRE vetoes
     */
    public static void validateQuorumAndMerit(int assignedPanelists, List<String> recommendations) {
        int submitted = recommendations == null ? 0 : recommendations.size();
        int requiredQuorum = assignedPanelists <= 1 ? Math.max(1, assignedPanelists) : Math.min(assignedPanelists, Math.max(2, assignedPanelists));
        if (submitted < requiredQuorum) {
            throw new ProblemJson.ApiException(422, "QUORUM_OR_RECOMMENDATION_FAILED", "Unprocessable Entity",
                    "Panel quorum not met: submitted=" + submitted + ", required=" + requiredQuorum + ".");
        }
        int positive = 0;
        for (String rec : recommendations) {
            String r = rec == null ? "" : rec.trim().toUpperCase();
            if ("NO_HIRE".equals(r)) {
                throw new ProblemJson.ApiException(422, "QUORUM_OR_RECOMMENDATION_FAILED", "Unprocessable Entity",
                        "Unresolved NO_HIRE veto blocks selection advancement.");
            }
            if ("HIRE".equals(r) || "STRONG_HIRE".equals(r)) {
                positive++;
            }
        }
        if (positive * 2 <= submitted) {
            throw new ProblemJson.ApiException(422, "QUORUM_OR_RECOMMENDATION_FAILED", "Unprocessable Entity",
                    "Majority HIRE/STRONG_HIRE recommendation required (positive=" + positive + "/" + submitted + ").");
        }
    }

    /**
     * Role-Based API Response Masking across R1-R4 (Blueprint V1.1 §7, US-031).
     */
    public static Map<String, Object> maskOfferForRole(Map<String, Object> offer, Hrm06SecurityContext ctx) {
        Map<String, Object> copy = new LinkedHashMap<String, Object>(offer);
        if (ctx.isCollegeAdmin() || ctx.isHod() || ctx.isFaculty() || ctx.isExternalPanelist() || ctx.isPublicCareers()) {
            copy.remove("proposedCtc");
            copy.remove("consolidatedPay");
            copy.remove("outOfBandJustification");
            copy.remove("acceptanceIp");
        } else if (ctx.isAuditor()) {
            if (copy.containsKey("proposedCtc") && copy.get("proposedCtc") != null) copy.put("proposedCtc", "[R4_MASKED]");
            if (copy.containsKey("consolidatedPay") && copy.get("consolidatedPay") != null) copy.put("consolidatedPay", "[R4_MASKED]");
            copy.remove("acceptanceIp");
        }
        return copy;
    }

    public static Map<String, Object> maskJoiningFormForRole(Map<String, Object> form, Hrm06SecurityContext ctx) {
        Map<String, Object> copy = new LinkedHashMap<String, Object>(form);
        copy.remove("bankDetailsEncrypted");
        if (ctx.isAuditor() || ctx.isPrincipal() || ctx.isCollegeAdmin()) {
            if (copy.get("govIdMasked") != null) {
                copy.put("govIdMasked", SecurityMasker.maskIdentifier(String.valueOf(copy.get("govIdMasked"))));
            }
            copy.put("bankAccountMasked", "******[MASKED]");
        }
        return copy;
    }

    public static Map<String, Object> projectPublicPostingR1(Map<String, Object> posting) {
        Map<String, Object> r1 = new LinkedHashMap<String, Object>();
        r1.put("id", posting.get("id"));
        r1.put("postingCode", posting.get("postingCode"));
        r1.put("title", posting.get("title"));
        r1.put("departmentId", posting.get("departmentId"));
        r1.put("collegeId", posting.get("collegeId"));
        r1.put("channel", posting.get("channel"));
        r1.put("eligibilitySummary", posting.get("eligibilitySummary"));
        r1.put("descriptionPublic", posting.get("descriptionPublic"));
        r1.put("openAt", posting.get("openAt"));
        r1.put("closeAt", posting.get("closeAt"));
        r1.put("status", posting.get("status"));
        return r1;
    }

    private static Set<String> setOf(String... items) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(items)));
    }
}
