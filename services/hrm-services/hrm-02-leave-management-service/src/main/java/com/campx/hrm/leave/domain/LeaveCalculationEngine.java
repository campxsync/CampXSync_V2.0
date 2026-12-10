package com.campx.hrm.leave.domain;

import com.campx.hrm.leave.util.ProblemJson;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Authoritative Java Leave Calculation, Eligibility & Lifecycle State Machine Engine (US-024..031, US-052, US-066).
 */
public final class LeaveCalculationEngine {

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS;

    static {
        Map<String, Set<String>> m = new HashMap<>();
        m.put("DRAFT", new HashSet<>(Arrays.asList("SUBMITTED", "PENDING_APPROVAL", "WITHDRAWN")));
        m.put("SUBMITTED", new HashSet<>(Arrays.asList("PENDING_APPROVAL", "WITHDRAWN")));
        m.put("PENDING_APPROVAL", new HashSet<>(Arrays.asList("APPROVED", "REJECTED", "RETURNED", "WITHDRAWN")));
        m.put("RETURNED", new HashSet<>(Arrays.asList("SUBMITTED", "PENDING_APPROVAL", "WITHDRAWN")));
        m.put("APPROVED", new HashSet<>(Arrays.asList("SCHEDULED", "AVAILED", "COMPLETED", "CANCELLED")));
        m.put("SCHEDULED", new HashSet<>(Arrays.asList("AVAILED", "COMPLETED", "CANCELLED")));
        m.put("AVAILED", new HashSet<>(Arrays.asList("COMPLETED", "CANCELLED")));
        m.put("REJECTED", Collections.<String>emptySet());
        m.put("WITHDRAWN", Collections.<String>emptySet());
        m.put("CANCELLED", Collections.<String>emptySet());
        m.put("COMPLETED", Collections.<String>emptySet());
        ALLOWED_TRANSITIONS = Collections.unmodifiableMap(m);
    }

    private LeaveCalculationEngine() {}

    public static void assertValidTransition(String fromStatus, String toStatus) {
        Set<String> allowed = ALLOWED_TRANSITIONS.get(fromStatus);
        if (allowed == null || !allowed.contains(toStatus)) {
            throw new ProblemJson.ApiException(409, "HRM02_ILLEGAL_TRANSITION", "Conflict",
                    "Illegal leave lifecycle transition from " + fromStatus + " to " + toStatus + ".");
        }
    }

    public static double computeAvailableBalance(double opening, double allocated, double adjustment,
                                                 double restored, double consumed, double reserved, double lapsed) {
        return round2(opening + allocated + adjustment + restored - consumed - reserved - lapsed);
    }

    public static double computeJoiningProration(double annualQuota, LocalDate joinDate, int periodYear) {
        if (annualQuota <= 0) return 0.0;
        if (joinDate == null || joinDate.getYear() < periodYear) return round2(annualQuota);
        if (joinDate.getYear() > periodYear) return 0.0;
        int remainingMonths = 12 - joinDate.getMonthValue() + 1;
        return round2((annualQuota / 12.0) * remainingMonths);
    }

    public static Map<String, Double> computeRollover(double unusedBalance, double carryForwardCap) {
        double safeUnused = Math.max(0.0, unusedBalance);
        double carried = Math.min(safeUnused, Math.max(0.0, carryForwardCap));
        double expired = round2(safeUnused - carried);
        Map<String, Double> res = new LinkedHashMap<>();
        res.put("carriedForward", round2(carried));
        res.put("expired", expired);
        return res;
    }

    public static final class DayBreakdown {
        public final LocalDate date;
        public final double fraction;
        public final String halfDaySlot;
        public final boolean isHoliday;
        public final boolean isWeeklyOff;
        public final boolean isSandwichCounted;

        public DayBreakdown(LocalDate date, double fraction, String halfDaySlot,
                            boolean isHoliday, boolean isWeeklyOff, boolean isSandwichCounted) {
            this.date = date;
            this.fraction = fraction;
            this.halfDaySlot = halfDaySlot;
            this.isHoliday = isHoliday;
            this.isWeeklyOff = isWeeklyOff;
            this.isSandwichCounted = isSandwichCounted;
        }
    }

    public static final class CalculationResult {
        public final double totalDays;
        public final List<DayBreakdown> days;

        public CalculationResult(double totalDays, List<DayBreakdown> days) {
            this.totalDays = totalDays;
            this.days = days;
        }
    }

    public static CalculationResult calculateDays(
            LocalDate fromDate,
            LocalDate toDate,
            String halfDaySlot,
            boolean halfDayEnabled,
            boolean sandwichRule,
            Set<LocalDate> holidays,
            Set<DayOfWeek> weeklyOffs,
            Integer minNoticeDays,
            Double maxConsecutiveDays,
            List<LocalDate[]> blackoutWindows,
            LocalDate referenceToday
    ) {
        if (fromDate == null || toDate == null) {
            throw new ProblemJson.ApiException(400, "HRM02_INVALID_DATES", "Bad Request",
                    "fromDate and toDate are required.");
        }
        if (toDate.isBefore(fromDate)) {
            throw new ProblemJson.ApiException(422, "HRM02_INVALID_DATE_RANGE", "Unprocessable Entity",
                    "toDate must be on or after fromDate.");
        }
        String slot = (halfDaySlot == null || halfDaySlot.trim().isEmpty()) ? "FULL_DAY" : halfDaySlot.trim();
        boolean isHalfDay = "FIRST_HALF".equals(slot) || "SECOND_HALF".equals(slot);
        if (isHalfDay && !halfDayEnabled) {
            throw new ProblemJson.ApiException(422, "HRM02_HALF_DAY_DISABLED", "Unprocessable Entity",
                    "Half-day requests are disabled for this leave type/policy.");
        }
        if (isHalfDay && !fromDate.equals(toDate)) {
            throw new ProblemJson.ApiException(422, "HRM02_HALF_DAY_SINGLE_DATE", "Unprocessable Entity",
                    "Half-day leave must have fromDate equal to toDate.");
        }
        if (minNoticeDays != null && minNoticeDays > 0 && referenceToday != null) {
            long noticeGiven = ChronoUnit.DAYS.between(referenceToday, fromDate);
            if (noticeGiven >= 0 && noticeGiven < minNoticeDays) {
                throw new ProblemJson.ApiException(422, "HRM02_NOTICE_PERIOD_VIOLATION", "Unprocessable Entity",
                        "Minimum advance notice of " + minNoticeDays + " days is required.");
            }
        }
        if (blackoutWindows != null) {
            for (LocalDate[] win : blackoutWindows) {
                if (win != null && win.length == 2 && win[0] != null && win[1] != null) {
                    if (!toDate.isBefore(win[0]) && !fromDate.isAfter(win[1])) {
                        throw new ProblemJson.ApiException(422, "HRM02_BLACKOUT_WINDOW", "Unprocessable Entity",
                                "Leave dates fall inside a configured blackout/restricted window.");
                    }
                }
            }
        }

        List<DayBreakdown> list = new ArrayList<>();
        double total = 0.0;
        LocalDate cur = fromDate;
        while (!cur.isAfter(toDate)) {
            boolean hol = holidays != null && holidays.contains(cur);
            boolean off = weeklyOffs != null && weeklyOffs.contains(cur.getDayOfWeek());
            boolean nonWorking = hol || off;
            double frac;
            boolean sandwichCounted = false;
            if (nonWorking) {
                if (sandwichRule) {
                    frac = isHalfDay ? 0.5 : 1.0;
                    sandwichCounted = true;
                } else {
                    frac = 0.0;
                }
            } else {
                frac = isHalfDay ? 0.5 : 1.0;
            }
            if (frac > 0.0) {
                total += frac;
            }
            list.add(new DayBreakdown(cur, frac, isHalfDay ? slot : "FULL_DAY", hol, off, sandwichCounted));
            cur = cur.plusDays(1);
        }

        total = round2(total);
        if (total <= 0.0) {
            throw new ProblemJson.ApiException(422, "HRM02_ZERO_WORKING_DAYS", "Unprocessable Entity",
                    "Selected date range contains zero chargeable leave days.");
        }
        if (maxConsecutiveDays != null && maxConsecutiveDays > 0 && total > maxConsecutiveDays) {
            throw new ProblemJson.ApiException(422, "HRM02_MAX_CONSECUTIVE_EXCEEDED", "Unprocessable Entity",
                    "Requested days (" + total + ") exceed maximum consecutive limit (" + maxConsecutiveDays + ").");
        }
        return new CalculationResult(total, list);
    }

    public static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
