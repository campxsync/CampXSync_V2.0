package com.campx.hrm.exit.domain;

import com.campx.hrm.exit.util.ProblemJson;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Authoritative 14-state ExitCase state machine, 6-status clearance lifecycle,
 * 10 separation types, and Option A HRM-01 status mapping (US-013, Blueprint V1.1.1 §5.1).
 */
public final class ExitStateMachine {

    public static final String DRAFT = "DRAFT";
    public static final String SUBMITTED = "SUBMITTED";
    public static final String HOD_REVIEWED = "HOD_REVIEWED";
    public static final String PENDING_PRINCIPAL_APPROVAL = "PENDING_PRINCIPAL_APPROVAL";
    public static final String APPROVED_ON_NOTICE = "APPROVED_ON_NOTICE";
    public static final String WITHDRAWAL_REQUESTED = "WITHDRAWAL_REQUESTED";
    public static final String CLEARANCE_IN_PROGRESS = "CLEARANCE_IN_PROGRESS";
    public static final String READY_FOR_CLOSURE = "READY_FOR_CLOSURE";
    public static final String CLOSURE_PARTIAL_FAILED = "CLOSURE_PARTIAL_FAILED";
    public static final String CLOSED_SEPARATED = "CLOSED_SEPARATED";
    public static final String WITHDRAWN = "WITHDRAWN";
    public static final String REJECTED = "REJECTED";
    public static final String CANCELLED = "CANCELLED";
    public static final String REVERSED = "REVERSED";

    public static final Set<String> ALL_CASE_STATES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            DRAFT, SUBMITTED, HOD_REVIEWED, PENDING_PRINCIPAL_APPROVAL,
            APPROVED_ON_NOTICE, WITHDRAWAL_REQUESTED, CLEARANCE_IN_PROGRESS,
            READY_FOR_CLOSURE, CLOSURE_PARTIAL_FAILED, CLOSED_SEPARATED,
            WITHDRAWN, REJECTED, CANCELLED, REVERSED
    )));

    public static final Set<String> TERMINAL_STATES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            CLOSED_SEPARATED, WITHDRAWN, REJECTED, CANCELLED, REVERSED
    )));

    public static final Set<String> ALL_CLEARANCE_STATUSES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "PENDING", "NOT_APPLICABLE", "DUES_FLAGGED", "CLEARED", "CLEARED_WITH_RECOVERY", "VOIDED"
    )));

    public static final Set<String> ALL_SEPARATION_TYPES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "RESIGNATION", "RETIREMENT", "EARLY_RETIREMENT", "CONTRACT_END",
            "PROBATION_NON_CONFIRMATION", "MUTUAL_SEPARATION", "DEPUTATION_END",
            "TERMINATION", "ABSCONDING", "DEATH_IN_SERVICE"
    )));

    public static final Set<String> IMMEDIATE_REVOCATION_TYPES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "TERMINATION", "ABSCONDING", "DEATH_IN_SERVICE"
    )));

    public static final Set<String> R05_OR_DELEGATE_ONLY_TYPES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "TERMINATION", "ABSCONDING"
    )));

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = new HashMap<String, Set<String>>();

    static {
        ALLOWED_TRANSITIONS.put(DRAFT, setOf(SUBMITTED, CANCELLED));
        ALLOWED_TRANSITIONS.put(SUBMITTED, setOf(HOD_REVIEWED, PENDING_PRINCIPAL_APPROVAL, APPROVED_ON_NOTICE, CANCELLED));
        ALLOWED_TRANSITIONS.put(HOD_REVIEWED, setOf(APPROVED_ON_NOTICE, REJECTED));
        ALLOWED_TRANSITIONS.put(PENDING_PRINCIPAL_APPROVAL, setOf(APPROVED_ON_NOTICE, REJECTED));
        ALLOWED_TRANSITIONS.put(APPROVED_ON_NOTICE, setOf(CLEARANCE_IN_PROGRESS, WITHDRAWAL_REQUESTED, REVERSED));
        ALLOWED_TRANSITIONS.put(CLEARANCE_IN_PROGRESS, setOf(READY_FOR_CLOSURE, WITHDRAWAL_REQUESTED, REVERSED));
        ALLOWED_TRANSITIONS.put(WITHDRAWAL_REQUESTED, setOf(WITHDRAWN, APPROVED_ON_NOTICE, CLEARANCE_IN_PROGRESS));
        ALLOWED_TRANSITIONS.put(READY_FOR_CLOSURE, setOf(CLEARANCE_IN_PROGRESS, CLOSED_SEPARATED, CLOSURE_PARTIAL_FAILED, REVERSED));
        ALLOWED_TRANSITIONS.put(CLOSURE_PARTIAL_FAILED, setOf(CLOSED_SEPARATED));
        ALLOWED_TRANSITIONS.put(CLOSED_SEPARATED, Collections.<String>emptySet());
        ALLOWED_TRANSITIONS.put(WITHDRAWN, Collections.<String>emptySet());
        ALLOWED_TRANSITIONS.put(REJECTED, Collections.<String>emptySet());
        ALLOWED_TRANSITIONS.put(CANCELLED, Collections.<String>emptySet());
        ALLOWED_TRANSITIONS.put(REVERSED, Collections.<String>emptySet());
    }

    private ExitStateMachine() {}

    public static boolean canTransition(String fromState, String toState) {
        if (fromState == null || toState == null) return false;
        Set<String> allowed = ALLOWED_TRANSITIONS.get(fromState);
        return allowed != null && allowed.contains(toState);
    }

    public static void requireTransition(String fromState, String toState) {
        if (!canTransition(fromState, toState)) {
            throw new ProblemJson.ApiException(422, "HRM07_INVALID_TRANSITION", "Unprocessable Entity",
                    "Transition from " + fromState + " to " + toState + " is not allowed.");
        }
    }

    public static boolean isImmediateRevocationType(String separationType) {
        return separationType != null && IMMEDIATE_REVOCATION_TYPES.contains(separationType);
    }

    public static boolean isR05OrDelegateOnlyType(String separationType) {
        return separationType != null && R05_OR_DELEGATE_ONLY_TYPES.contains(separationType);
    }

    /**
     * Step 0 Option A locked HRM-01 status alignment:
     *   ON_NOTICE -> NOTICE_PERIOD
     *   RESIGNATION/MUTUAL/CONTRACT_END/PROBATION/DEPUTATION -> EXITED
     *   RETIREMENT/EARLY_RETIREMENT -> RETIRED
     *   TERMINATION/ABSCONDING -> EXITED (with exit_reason = 'TERMINATED')
     *   DEATH_IN_SERVICE -> DECEASED
     */
    public static String mapHrm01FinalStatus(String separationType) {
        if ("RETIREMENT".equals(separationType) || "EARLY_RETIREMENT".equals(separationType)) {
            return "RETIRED";
        }
        if ("DEATH_IN_SERVICE".equals(separationType)) {
            return "DECEASED";
        }
        return "EXITED";
    }

    public static String mapHrm01ExitReason(String separationType) {
        if ("TERMINATION".equals(separationType) || "ABSCONDING".equals(separationType)) {
            return "TERMINATED";
        }
        return separationType;
    }

    public static String mapLetterType(String separationType) {
        if ("TERMINATION".equals(separationType)) return "LETTER_TERMINATION_NOTICE";
        if ("ABSCONDING".equals(separationType)) return "LETTER_ABSCONDING_NOTICE";
        if ("DEATH_IN_SERVICE".equals(separationType)) return "LETTER_SERVICE_STATUTORY_CERTIFICATE";
        return "LETTER_RELIEVING";
    }

    private static Set<String> setOf(String... items) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(items)));
    }
}
