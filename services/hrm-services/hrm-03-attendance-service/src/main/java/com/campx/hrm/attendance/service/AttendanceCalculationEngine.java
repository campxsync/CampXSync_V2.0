package com.campx.hrm.attendance.service;

import com.campx.hrm.attendance.util.ProblemJson;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure domain calculation engine and lifecycle state machines for HRM-03 (US-026, US-032, US-033, US-040, US-073, US-074).
 */
public final class AttendanceCalculationEngine {

    private static final Map<String, Set<String>> DAILY_TRANSITIONS = new HashMap<>();
    private static final Map<String, Set<String>> REG_TRANSITIONS = new HashMap<>();

    static {
        DAILY_TRANSITIONS.put("SCHEDULED", new HashSet<>(Arrays.asList("CHECKED_IN", "MISSED_PUNCH", "REGULARIZATION", "CALCULATED", "FINALIZED")));
        DAILY_TRANSITIONS.put("CHECKED_IN", new HashSet<>(Arrays.asList("CHECKED_OUT", "MISSED_PUNCH", "REGULARIZATION")));
        DAILY_TRANSITIONS.put("CHECKED_OUT", new HashSet<>(Arrays.asList("CHECKED_IN", "CALCULATED", "REGULARIZATION")));
        DAILY_TRANSITIONS.put("MISSED_PUNCH", new HashSet<>(Arrays.asList("REGULARIZATION", "CALCULATED")));
        DAILY_TRANSITIONS.put("REGULARIZATION", new HashSet<>(Arrays.asList("CALCULATED", "FINALIZED")));
        DAILY_TRANSITIONS.put("CALCULATED", new HashSet<>(Arrays.asList("FINALIZED", "REGULARIZATION", "CHECKED_IN")));
        DAILY_TRANSITIONS.put("FINALIZED", new HashSet<>(Collections.singletonList("PROCESSED")));
        DAILY_TRANSITIONS.put("PROCESSED", Collections.emptySet());

        REG_TRANSITIONS.put("DRAFT", new HashSet<>(Arrays.asList("SUBMITTED", "PENDING_APPROVAL", "WITHDRAWN", "CANCELLED")));
        REG_TRANSITIONS.put("SUBMITTED", new HashSet<>(Arrays.asList("PENDING_APPROVAL", "WITHDRAWN", "CANCELLED")));
        REG_TRANSITIONS.put("PENDING_APPROVAL", new HashSet<>(Arrays.asList("APPROVED", "REJECTED", "RETURNED", "WITHDRAWN", "CANCELLED")));
        REG_TRANSITIONS.put("PENDING", new HashSet<>(Arrays.asList("APPROVED", "REJECTED", "RETURNED", "WITHDRAWN", "CANCELLED")));
        REG_TRANSITIONS.put("RETURNED", new HashSet<>(Arrays.asList("SUBMITTED", "PENDING_APPROVAL", "WITHDRAWN", "CANCELLED")));
        REG_TRANSITIONS.put("APPROVED", new HashSet<>(Collections.singletonList("FINALIZED")));
        REG_TRANSITIONS.put("REJECTED", Collections.emptySet());
        REG_TRANSITIONS.put("FINALIZED", Collections.emptySet());
        REG_TRANSITIONS.put("WITHDRAWN", Collections.emptySet());
        REG_TRANSITIONS.put("CANCELLED", Collections.emptySet());
    }

    private AttendanceCalculationEngine() {}

    public static void assertDailyTransition(String fromState, String toState) {
        if (fromState == null || fromState.equals(toState)) return;
        Set<String> allowed = DAILY_TRANSITIONS.get(fromState);
        if (allowed == null || !allowed.contains(toState)) {
            throw new ProblemJson.ApiException(409, "HRM03_ILLEGAL_DAILY_TRANSITION", "Conflict",
                    "Illegal daily attendance lifecycle transition from " + fromState + " to " + toState);
        }
    }

    public static void assertRegularizationTransition(String fromState, String toState) {
        if (fromState == null || fromState.equals(toState)) return;
        Set<String> allowed = REG_TRANSITIONS.get(fromState);
        if (allowed == null || !allowed.contains(toState)) {
            throw new ProblemJson.ApiException(409, "HRM03_ILLEGAL_REGULARIZATION_TRANSITION", "Conflict",
                    "Illegal regularization transition from " + fromState + " to " + toState);
        }
    }

    /**
     * 5-tier precedence rank (lowest rank number = highest specificity, US-073).
     * Employee (1) -> Dept+EmpType (2) -> Dept (3) -> College/Campus (4) -> Institution (5).
     */
    public static int scopePrecedenceRank(String scopeType) {
        if ("EMPLOYEE".equals(scopeType)) return 1;
        if ("DEPARTMENT_EMP_TYPE".equals(scopeType)) return 2;
        if ("DEPARTMENT".equals(scopeType)) return 3;
        if ("COLLEGE".equals(scopeType) || "CAMPUS".equals(scopeType)) return 4;
        return 5;
    }

    /**
     * Attributes a punch timestamp to the shift-start attendance date for cross-midnight night shifts (US-074).
     */
    public static LocalDate resolveAttendanceDate(Instant punchedAt, ZoneId zone, boolean isNightShift,
                                                  LocalTime shiftStart, LocalTime cutoffTime) {
        ZonedDateTime zdt = punchedAt.atZone(zone);
        LocalDate localDate = zdt.toLocalDate();
        if (isNightShift && cutoffTime != null && zdt.toLocalTime().isBefore(cutoffTime)) {
            return localDate.minusDays(1);
        }
        return localDate;
    }

    public static final class PunchPair {
        public final Instant inTime;
        public final Instant outTime;
        public PunchPair(Instant inTime, Instant outTime) {
            this.inTime = inTime;
            this.outTime = outTime;
        }
    }

    public static final class CalculationResult {
        public final int workedMinutes;
        public final int breakDeductedMinutes;
        public final int lateMinutes;
        public final int earlyDepartureMinutes;
        public final int overtimeMinutes;
        public final String primaryStatus;
        public final List<String> conditionFlags;

        public CalculationResult(int workedMinutes, int breakDeductedMinutes, int lateMinutes,
                                 int earlyDepartureMinutes, int overtimeMinutes,
                                 String primaryStatus, List<String> conditionFlags) {
            this.workedMinutes = workedMinutes;
            this.breakDeductedMinutes = breakDeductedMinutes;
            this.lateMinutes = lateMinutes;
            this.earlyDepartureMinutes = earlyDepartureMinutes;
            this.overtimeMinutes = overtimeMinutes;
            this.primaryStatus = primaryStatus;
            this.conditionFlags = conditionFlags;
        }
    }

    public static CalculationResult calculate(
            LocalDate attendanceDate,
            ZoneId zone,
            LocalTime shiftStart,
            LocalTime shiftEnd,
            boolean isNightShift,
            int breakMinutes,
            int graceMinutes,
            int lateAfterMinutes,
            int earlyDepartureThresholdMinutes,
            int halfDayMinutes,
            int fullDayMinutes,
            boolean overtimeEligible,
            int overtimeAfterMinutes,
            boolean isHoliday,
            boolean isWeeklyOff,
            boolean isOnLeave,
            String dutyStatusOverride,
            boolean isRegularized,
            List<PunchPair> pairs) {

        List<String> flags = new ArrayList<>();
        if (isRegularized) flags.add("REGULARIZED");

        int rawWorked = 0;
        Instant firstIn = null;
        Instant lastOut = null;
        if (pairs != null) {
            for (PunchPair p : pairs) {
                if (p.inTime != null && (firstIn == null || p.inTime.isBefore(firstIn))) firstIn = p.inTime;
                if (p.outTime != null && (lastOut == null || p.outTime.isAfter(lastOut))) lastOut = p.outTime;
                if (p.inTime != null && p.outTime != null) {
                    if (p.outTime.isBefore(p.inTime)) {
                        throw new ProblemJson.ApiException(409, "HRM03_INVALID_PUNCH_SEQUENCE", "Conflict",
                                "Check-out timestamp cannot precede check-in timestamp.");
                    }
                    rawWorked += (int) Duration.between(p.inTime, p.outTime).toMinutes();
                }
            }
        }
        int appliedBreak = (rawWorked > breakMinutes && breakMinutes > 0) ? breakMinutes : 0;
        int worked = Math.max(0, rawWorked - appliedBreak);

        int lateMins = 0;
        int earlyMins = 0;
        if (shiftStart != null && firstIn != null && !isHoliday && !isWeeklyOff) {
            ZonedDateTime schedStart = ZonedDateTime.of(attendanceDate, shiftStart, zone);
            long diff = Duration.between(schedStart, firstIn.atZone(zone)).toMinutes();
            if (diff > graceMinutes && diff > lateAfterMinutes) {
                lateMins = (int) diff;
                flags.add("LATE");
            }
        }
        if (shiftEnd != null && lastOut != null && !isHoliday && !isWeeklyOff) {
            LocalDate endDate = isNightShift ? attendanceDate.plusDays(1) : attendanceDate;
            ZonedDateTime schedEnd = ZonedDateTime.of(endDate, shiftEnd, zone);
            long diff = Duration.between(lastOut.atZone(zone), schedEnd).toMinutes();
            if (diff > earlyDepartureThresholdMinutes) {
                earlyMins = (int) diff;
                flags.add("EARLY_DEPARTURE");
            }
        }

        int otMins = 0;
        if (overtimeEligible && worked > overtimeAfterMinutes) {
            otMins = worked - overtimeAfterMinutes;
            flags.add("OVERTIME");
        }

        String status;
        if (dutyStatusOverride != null && !dutyStatusOverride.trim().isEmpty()) {
            status = dutyStatusOverride.trim();
        } else if (isHoliday) {
            status = "HOLIDAY";
        } else if (isWeeklyOff) {
            status = "WEEKLY_OFF";
        } else if (isOnLeave && firstIn == null) {
            status = "ON_LEAVE";
        } else if (firstIn != null && lastOut == null) {
            status = "MISSING_PUNCH";
        } else if (firstIn == null) {
            status = "ABSENT";
        } else if (worked >= fullDayMinutes) {
            status = "PRESENT";
        } else if (worked >= halfDayMinutes) {
            status = "HALF_DAY";
        } else {
            status = "ABSENT";
        }

        return new CalculationResult(worked, appliedBreak, lateMins, earlyMins, otMins, status, flags);
    }
}
