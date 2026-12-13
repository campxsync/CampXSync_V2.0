package com.campx.hrm.exit.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * IST (Asia/Kolkata) Notice Period, Waiver vs. Buyout Recovery & Working-Day SLA Engine (US-012).
 * Strictly reads all policy numbers from hrm.exit_policies (ZERO hard-coded policy numbers).
 */
public final class NoticeEngine {

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private NoticeEngine() {}

    public static LocalDate todayIst() {
        return LocalDate.now(IST);
    }

    public static ZonedDateTime revocationDueAtIst(LocalDate approvedLwd, int revocationHourIst) {
        return approvedLwd.atTime(revocationHourIst, 0).atZone(IST);
    }

    public static final class NoticeComputation {
        public final int policyNoticeDays;
        public final LocalDate clockStartDate;
        public final LocalDate standardLwd;
        public final LocalDate effectiveLwd;
        public final int shortfallDays;
        public final int waivedDays;
        public final int buyoutRecoveryDays;
        public final int leaveExtensionDays;

        public NoticeComputation(int policyNoticeDays, LocalDate clockStartDate, LocalDate standardLwd,
                                 LocalDate effectiveLwd, int shortfallDays, int waivedDays,
                                 int buyoutRecoveryDays, int leaveExtensionDays) {
            this.policyNoticeDays = policyNoticeDays;
            this.clockStartDate = clockStartDate;
            this.standardLwd = standardLwd;
            this.effectiveLwd = effectiveLwd;
            this.shortfallDays = shortfallDays;
            this.waivedDays = waivedDays;
            this.buyoutRecoveryDays = buyoutRecoveryDays;
            this.leaveExtensionDays = leaveExtensionDays;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("policyNoticeDays", Integer.valueOf(policyNoticeDays));
            m.put("clockStartDate", clockStartDate.toString());
            m.put("standardLwd", standardLwd.toString());
            m.put("effectiveLwd", effectiveLwd.toString());
            m.put("shortfallDays", Integer.valueOf(shortfallDays));
            m.put("waivedDays", Integer.valueOf(waivedDays));
            m.put("buyoutRecoveryDays", Integer.valueOf(buyoutRecoveryDays));
            m.put("leaveExtensionDays", Integer.valueOf(leaveExtensionDays));
            m.put("timezone", "Asia/Kolkata");
            return m;
        }
    }

    /**
     * Computes IST notice period, standard LWD, and WAIVER vs BUYOUT_RECOVERY split.
     * Auto-waives notice on DEATH_IN_SERVICE (0 buyout recovery).
     */
    public static NoticeComputation compute(
            String separationType,
            int policyNoticeDays,
            String clockStartMode,
            LocalDate submissionDateIst,
            LocalDate acceptanceDateIst,
            LocalDate requestedOrApprovedLwd,
            boolean leaveExtendsLwd,
            int noticeLeaveDays,
            int approvedWaivedDays
    ) {
        LocalDate anchor = ("DAY_AFTER_ACCEPTANCE".equals(clockStartMode) && acceptanceDateIst != null)
                ? acceptanceDateIst
                : (submissionDateIst != null ? submissionDateIst : todayIst());

        if ("DEATH_IN_SERVICE".equals(separationType)) {
            LocalDate lwd = requestedOrApprovedLwd != null ? requestedOrApprovedLwd : anchor;
            return new NoticeComputation(0, anchor, lwd, lwd, 0, 0, 0, 0);
        }

        int noticeDays = Math.max(0, policyNoticeDays);
        LocalDate clockStart = anchor.plusDays(1);
        int leaveExt = (leaveExtendsLwd && noticeLeaveDays > 0) ? noticeLeaveDays : 0;
        LocalDate standardLwd = noticeDays == 0 ? anchor : clockStart.plusDays(noticeDays - 1L + leaveExt);
        LocalDate effectiveLwd = requestedOrApprovedLwd != null ? requestedOrApprovedLwd : standardLwd;

        int shortfall = 0;
        if (effectiveLwd.isBefore(standardLwd)) {
            shortfall = (int) ChronoUnit.DAYS.between(effectiveLwd, standardLwd);
        }
        int waived = Math.min(Math.max(0, approvedWaivedDays), shortfall);
        int buyout = Math.max(0, shortfall - waived);

        return new NoticeComputation(noticeDays, clockStart, standardLwd, effectiveLwd, shortfall, waived, buyout, leaveExt);
    }

    public static boolean isWithinWithdrawalCutoff(LocalDate todayIst, LocalDate approvedLwd, int withdrawalCutoffDays) {
        if (approvedLwd == null) return true;
        long daysUntilLwd = ChronoUnit.DAYS.between(todayIst, approvedLwd);
        return daysUntilLwd >= Math.max(0, withdrawalCutoffDays);
    }

    public static LocalDate addWorkingDays(LocalDate startDateIst, int workingDays, List<String> weeklyOffDayNames) {
        Set<DayOfWeek> offDays = parseWeeklyOffDays(weeklyOffDayNames);
        LocalDate cursor = startDateIst;
        int added = 0;
        int target = Math.max(1, workingDays);
        while (added < target) {
            cursor = cursor.plusDays(1);
            if (!offDays.contains(cursor.getDayOfWeek())) {
                added++;
            }
        }
        return cursor;
    }

    public static int resolveCadreNoticeDays(Map<String, Object> cadreNoticeMap, String staffCategory) {
        if (cadreNoticeMap == null || cadreNoticeMap.isEmpty()) return 0;
        String key = staffCategory == null ? "" : staffCategory.trim().toUpperCase(Locale.ROOT);
        Object val = cadreNoticeMap.get(key);
        if (val == null) val = cadreNoticeMap.get("NON_TEACHING");
        if (val == null) {
            for (Object any : cadreNoticeMap.values()) {
                val = any;
                break;
            }
        }
        if (val instanceof Number) return Math.max(0, ((Number) val).intValue());
        try {
            return Math.max(0, Integer.parseInt(String.valueOf(val).trim()));
        } catch (Exception ex) {
            return 0;
        }
    }

    private static Set<DayOfWeek> parseWeeklyOffDays(List<String> names) {
        if (names == null || names.isEmpty()) {
            return Collections.singleton(DayOfWeek.SUNDAY);
        }
        Set<DayOfWeek> out = new HashSet<DayOfWeek>();
        for (String n : names) {
            if (n == null || n.trim().isEmpty()) continue;
            try {
                out.add(DayOfWeek.valueOf(n.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {}
        }
        if (out.isEmpty() || out.size() >= 7) {
            return Collections.singleton(DayOfWeek.SUNDAY);
        }
        return out;
    }
}
