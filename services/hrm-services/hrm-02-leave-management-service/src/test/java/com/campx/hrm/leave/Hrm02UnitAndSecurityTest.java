package com.campx.hrm.leave;

import com.campx.hrm.leave.domain.LeaveCalculationEngine;
import com.campx.hrm.leave.integration.Hrm01Client;
import com.campx.hrm.leave.integration.NotificationAdapter;
import com.campx.hrm.leave.security.Hrm02SecurityContext;
import com.campx.hrm.leave.util.JsonUtil;
import com.campx.hrm.leave.util.ProblemJson;
import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Unit & Security tests for HRM-02 Leave Management Service (US-018, US-024..029, US-052, US-060, US-074, US-075).
 */
public class Hrm02UnitAndSecurityTest {

    @Test
    public void lifecycleStateMachineRejectsIllegalTransitionsWith409() {
        LeaveCalculationEngine.assertValidTransition("DRAFT", "PENDING_APPROVAL");
        LeaveCalculationEngine.assertValidTransition("PENDING_APPROVAL", "APPROVED");
        LeaveCalculationEngine.assertValidTransition("APPROVED", "SCHEDULED");
        LeaveCalculationEngine.assertValidTransition("SCHEDULED", "AVAILED");
        LeaveCalculationEngine.assertValidTransition("AVAILED", "COMPLETED");

        try {
            LeaveCalculationEngine.assertValidTransition("REJECTED", "APPROVED");
            fail("Expected 409 Conflict for REJECTED -> APPROVED");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(409, ex.getStatus());
            assertEquals("HRM02_ILLEGAL_TRANSITION", ex.getCode());
        }

        try {
            LeaveCalculationEngine.assertValidTransition("COMPLETED", "DRAFT");
            fail("Expected 409 Conflict for COMPLETED -> DRAFT");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(409, ex.getStatus());
        }
    }

    @Test
    public void sandwichRuleAndHolidayCalculation() {
        Set<LocalDate> holidays = new HashSet<>(Collections.singletonList(LocalDate.of(2026, 12, 18)));
        Set<DayOfWeek> weeklyOffs = new HashSet<>(Collections.singletonList(DayOfWeek.SUNDAY));
        LocalDate fri = LocalDate.of(2026, 12, 18); // holiday
        LocalDate mon = LocalDate.of(2026, 12, 21); // working day (Sat=19 working, Sun=20 off)

        LeaveCalculationEngine.CalculationResult noSandwich = LeaveCalculationEngine.calculateDays(
                fri, mon, "FULL_DAY", true, false, holidays, weeklyOffs, null, null, null, LocalDate.of(2026, 12, 1));
        assertEquals(2.0, noSandwich.totalDays, 0.001); // Sat + Mon

        LeaveCalculationEngine.CalculationResult withSandwich = LeaveCalculationEngine.calculateDays(
                fri, mon, "FULL_DAY", true, true, holidays, weeklyOffs, null, null, null, LocalDate.of(2026, 12, 1));
        assertEquals(4.0, withSandwich.totalDays, 0.001); // Fri..Mon
    }

    @Test
    public void halfDayDisabledReturns422AndEnabledReturns0_5() {
        LocalDate mon = LocalDate.of(2026, 12, 21);
        LeaveCalculationEngine.CalculationResult ok = LeaveCalculationEngine.calculateDays(
                mon, mon, "FIRST_HALF", true, false, Collections.<LocalDate>emptySet(),
                Collections.singleton(DayOfWeek.SUNDAY), null, null, null, LocalDate.of(2026, 12, 1));
        assertEquals(0.5, ok.totalDays, 0.001);

        try {
            LeaveCalculationEngine.calculateDays(
                    mon, mon, "FIRST_HALF", false, false, Collections.<LocalDate>emptySet(),
                    Collections.singleton(DayOfWeek.SUNDAY), null, null, null, LocalDate.of(2026, 12, 1));
            fail("Expected 422 when half-day disabled");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM02_HALF_DAY_DISABLED", ex.getCode());
        }
    }

    @Test
    public void blackoutNoticeAndMaxConsecutiveReturn422() {
        LocalDate mon = LocalDate.of(2026, 12, 21);
        try {
            LeaveCalculationEngine.calculateDays(
                    mon, mon, "FULL_DAY", true, false, Collections.<LocalDate>emptySet(),
                    Collections.singleton(DayOfWeek.SUNDAY), 5, null, null, LocalDate.of(2026, 12, 19));
            fail("Expected 422 for notice period");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM02_NOTICE_PERIOD_VIOLATION", ex.getCode());
        }

        try {
            LeaveCalculationEngine.calculateDays(
                    mon, mon.plusDays(1), "FULL_DAY", true, false, Collections.<LocalDate>emptySet(),
                    Collections.singleton(DayOfWeek.SUNDAY), null, null,
                    Collections.singletonList(new LocalDate[]{LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 25)}),
                    LocalDate.of(2026, 12, 1));
            fail("Expected 422 for blackout window");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM02_BLACKOUT_WINDOW", ex.getCode());
        }
    }

    @Test
    public void prorationRolloverAndBalanceFormula() {
        assertEquals(6.0, LeaveCalculationEngine.computeJoiningProration(12.0, LocalDate.of(2026, 7, 1), 2026), 0.001);
        assertEquals(12.0, LeaveCalculationEngine.computeJoiningProration(12.0, LocalDate.of(2025, 3, 1), 2026), 0.001);

        Map<String, Double> roll = LeaveCalculationEngine.computeRollover(10.0, 4.0);
        assertEquals(4.0, roll.get("carriedForward"), 0.001);
        assertEquals(6.0, roll.get("expired"), 0.001);

        assertEquals(9.5, LeaveCalculationEngine.computeAvailableBalance(2.0, 12.0, 1.0, 0.5, 4.0, 1.0, 1.0), 0.001);
    }

    @Test
    public void hrm01AllowlistStripsT4IdentifiersAndPii() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("id", UUID.randomUUID().toString());
        raw.put("employeeNo", "EMP-2026-000001");
        raw.put("status", "ACTIVE");
        raw.put("employmentType", "PERMANENT");
        raw.put("dateOfJoining", "2024-06-01");
        raw.put("gender", "FEMALE");
        raw.put("identifiers", Arrays.asList("PAN-XXXX", "AADHAAR-XXXX"));
        raw.put("dateOfBirth", "1990-01-01");
        raw.put("officialPhone", "9999999999");

        Map<String, Object> projected = Hrm01Client.projectAllowlisted(raw);
        assertTrue(projected.containsKey("employeeId"));
        assertTrue(projected.containsKey("employmentType"));
        assertTrue(projected.containsKey("gender"));
        assertFalse(projected.containsKey("identifiers"));
        assertFalse(projected.containsKey("dateOfBirth"));
        assertFalse(projected.containsKey("officialPhone"));
    }

    @Test
    public void roleNormalizationAndDeniedRoles() {
        assertEquals("HR_MANAGER", Hrm02SecurityContext.normalizeRole("R17"));
        assertEquals("HR_OFFICER", Hrm02SecurityContext.normalizeRole("R18"));
        assertEquals("PRINCIPAL", Hrm02SecurityContext.normalizeRole("R05"));
        assertEquals("HOD", Hrm02SecurityContext.normalizeRole("R08"));
        assertEquals("COLLEGE_ADMIN", Hrm02SecurityContext.normalizeRole("R04"));
        assertEquals("FACULTY", Hrm02SecurityContext.normalizeRole("R10"));
        assertEquals("AUDITOR", Hrm02SecurityContext.normalizeRole("R28"));
        assertTrue(Hrm02SecurityContext.DENIED_ROLES.contains("R25"));
        assertTrue(Hrm02SecurityContext.DENIED_ROLES.contains("R26"));
        assertTrue(Hrm02SecurityContext.DENIED_ROLES.contains("R32"));
        assertTrue(Hrm02SecurityContext.DENIED_ROLES.contains("R37"));
        assertTrue(Hrm02SecurityContext.DENIED_ROLES.contains("SYSTEM_ADMIN"));
    }

    @Test
    public void notificationFailureIsIsolatedAndProblemJsonIsValid() {
        NotificationAdapter adapter = new NotificationAdapter();
        adapter.setSimulateFailure(true);
        assertFalse(adapter.dispatchLeaveNotification(UUID.randomUUID(), UUID.randomUUID(), "LeaveApplicationSubmitted", UUID.randomUUID(), "corr-1"));

        String pj = ProblemJson.build(409, "HRM02_INSUFFICIENT_BALANCE", "Conflict", "Insufficient balance", "/api/v1/hrm/02/applications/1/submit", "corr-1");
        Map<String, Object> parsed = JsonUtil.parseObject(pj);
        assertEquals(409, parsed.get("status"));
        assertEquals("HRM02_INSUFFICIENT_BALANCE", parsed.get("code"));
    }
}
