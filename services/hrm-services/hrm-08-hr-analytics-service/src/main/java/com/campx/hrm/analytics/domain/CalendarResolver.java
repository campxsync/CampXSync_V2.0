package com.campx.hrm.analytics.domain;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.format.DateTimeFormatter;

/**
 * Resolves tenant-configurable Academic Year (AY), Financial Year (FY),
 * and Calendar period keys from policy MM-DD boundaries (US-045).
 */
public final class CalendarResolver {

    private static final DateTimeFormatter MM_DD = DateTimeFormatter.ofPattern("MM-dd");

    private CalendarResolver() {}

    public static String resolvePeriodKey(LocalDate asOfDate, String periodCalendar,
                                          String ayStartMmdd, String fyStartMmdd) {
        if (asOfDate == null) asOfDate = LocalDate.now();
        String cal = periodCalendar == null ? "AY" : periodCalendar.trim().toUpperCase();
        if ("CALENDAR".equals(cal)) {
            return String.format("%04d-%02d", asOfDate.getYear(), asOfDate.getMonthValue());
        }
        String startMmdd = "FY".equals(cal)
                ? (fyStartMmdd == null || fyStartMmdd.isEmpty() ? "04-01" : fyStartMmdd)
                : (ayStartMmdd == null || ayStartMmdd.isEmpty() ? "06-01" : ayStartMmdd);
        MonthDay startMd = MonthDay.parse(startMmdd, MM_DD);
        LocalDate thisYearStart = startMd.atYear(asOfDate.getYear());
        int startYear = asOfDate.isBefore(thisYearStart) ? asOfDate.getYear() - 1 : asOfDate.getYear();
        int endYearShort = (startYear + 1) % 100;
        return cal + "-" + startYear + "-" + String.format("%02d", endYearShort);
    }

    public static LocalDate[] resolvePeriodBounds(LocalDate asOfDate, String periodCalendar,
                                                  String ayStartMmdd, String fyStartMmdd) {
        if (asOfDate == null) asOfDate = LocalDate.now();
        String cal = periodCalendar == null ? "AY" : periodCalendar.trim().toUpperCase();
        if ("CALENDAR".equals(cal)) {
            LocalDate start = asOfDate.withDayOfMonth(1);
            return new LocalDate[]{start, start.plusMonths(1).minusDays(1)};
        }
        String startMmdd = "FY".equals(cal)
                ? (fyStartMmdd == null || fyStartMmdd.isEmpty() ? "04-01" : fyStartMmdd)
                : (ayStartMmdd == null || ayStartMmdd.isEmpty() ? "06-01" : ayStartMmdd);
        MonthDay startMd = MonthDay.parse(startMmdd, MM_DD);
        LocalDate thisYearStart = startMd.atYear(asOfDate.getYear());
        LocalDate periodStart = asOfDate.isBefore(thisYearStart)
                ? startMd.atYear(asOfDate.getYear() - 1)
                : thisYearStart;
        LocalDate periodEnd = periodStart.plusYears(1).minusDays(1);
        return new LocalDate[]{periodStart, periodEnd};
    }
}
