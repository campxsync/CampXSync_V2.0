package com.campx.hrm.exit;

import com.campx.hrm.exit.domain.ExitStateMachine;
import com.campx.hrm.exit.domain.NoticeEngine;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.security.Hrm07SecurityMasker;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.hrm.exit.util.ProblemJson;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Gate G3 Unit & Security Tests for HRM-07 Exit Management Service (US-001, US-004, US-005, US-012, US-013).
 */
public class Hrm07UnitAndSecurityTest {

    @Test
    public void test14StateMachineAnd6ClearanceStatuses() {
        assertEquals(14, ExitStateMachine.ALL_CASE_STATES.size());
        assertEquals(6, ExitStateMachine.ALL_CLEARANCE_STATUSES.size());
        assertTrue(ExitStateMachine.ALL_CLEARANCE_STATUSES.contains("VOIDED"));
        assertEquals(10, ExitStateMachine.ALL_SEPARATION_TYPES.size());

        // Valid transitions
        assertTrue(ExitStateMachine.canTransition("DRAFT", "SUBMITTED"));
        assertTrue(ExitStateMachine.canTransition("DRAFT", "CANCELLED"));
        assertTrue(ExitStateMachine.canTransition("SUBMITTED", "CANCELLED"));
        assertTrue(ExitStateMachine.canTransition("SUBMITTED", "HOD_REVIEWED"));
        assertTrue(ExitStateMachine.canTransition("SUBMITTED", "PENDING_PRINCIPAL_APPROVAL"));
        assertTrue(ExitStateMachine.canTransition("APPROVED_ON_NOTICE", "WITHDRAWAL_REQUESTED"));
        assertTrue(ExitStateMachine.canTransition("WITHDRAWAL_REQUESTED", "WITHDRAWN"));
        assertTrue(ExitStateMachine.canTransition("WITHDRAWAL_REQUESTED", "CLEARANCE_IN_PROGRESS"));
        assertTrue(ExitStateMachine.canTransition("READY_FOR_CLOSURE", "CLEARANCE_IN_PROGRESS"));
        assertTrue(ExitStateMachine.canTransition("CLOSURE_PARTIAL_FAILED", "CLOSED_SEPARATED"));
        assertTrue(ExitStateMachine.canTransition("APPROVED_ON_NOTICE", "REVERSED"));

        // Illegal jumps blocked
        assertFalse(ExitStateMachine.canTransition("DRAFT", "CLOSED_SEPARATED"));
        assertFalse(ExitStateMachine.canTransition("CLOSED_SEPARATED", "WITHDRAWN"));
        assertFalse(ExitStateMachine.canTransition("CANCELLED", "APPROVED_ON_NOTICE"));
        assertFalse(ExitStateMachine.canTransition("REVERSED", "CLOSED_SEPARATED"));

        try {
            ExitStateMachine.requireTransition("DRAFT", "CLOSED_SEPARATED");
            fail("Expected 422 ApiException");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM07_INVALID_TRANSITION", ex.getCode());
        }
    }

    @Test
    public void testOptionAHrm01StatusMapping() {
        assertEquals("EXITED", ExitStateMachine.mapHrm01FinalStatus("RESIGNATION"));
        assertEquals("EXITED", ExitStateMachine.mapHrm01FinalStatus("MUTUAL_SEPARATION"));
        assertEquals("RETIRED", ExitStateMachine.mapHrm01FinalStatus("RETIREMENT"));
        assertEquals("RETIRED", ExitStateMachine.mapHrm01FinalStatus("EARLY_RETIREMENT"));
        assertEquals("EXITED", ExitStateMachine.mapHrm01FinalStatus("TERMINATION"));
        assertEquals("TERMINATED", ExitStateMachine.mapHrm01ExitReason("TERMINATION"));
        assertEquals("EXITED", ExitStateMachine.mapHrm01FinalStatus("ABSCONDING"));
        assertEquals("TERMINATED", ExitStateMachine.mapHrm01ExitReason("ABSCONDING"));
        assertEquals("DECEASED", ExitStateMachine.mapHrm01FinalStatus("DEATH_IN_SERVICE"));
    }

    @Test
    public void testIstNoticeWaiverAndBuyoutEngine() {
        LocalDate sub = LocalDate.of(2026, 12, 1);
        // 60 days starting day after submission (2026-12-02) => standard LWD 2027-01-30
        NoticeEngine.NoticeComputation std = NoticeEngine.compute(
                "RESIGNATION", 60, "DAY_AFTER_SUBMISSION", sub, null, null, false, 0, 0);
        assertEquals(LocalDate.of(2026, 12, 2), std.clockStartDate);
        assertEquals(LocalDate.of(2027, 1, 30), std.standardLwd);
        assertEquals(0, std.shortfallDays);
        assertEquals(0, std.buyoutRecoveryDays);

        // Requested early LWD 2027-01-10 => 20 days shortfall; 8 waived => 12 buyout recovery
        NoticeEngine.NoticeComputation early = NoticeEngine.compute(
                "RESIGNATION", 60, "DAY_AFTER_SUBMISSION", sub, null, LocalDate.of(2027, 1, 10), false, 0, 8);
        assertEquals(20, early.shortfallDays);
        assertEquals(8, early.waivedDays);
        assertEquals(12, early.buyoutRecoveryDays);

        // leaveExtendsLwd=true extends standard LWD by 5 days
        NoticeEngine.NoticeComputation ext = NoticeEngine.compute(
                "RESIGNATION", 60, "DAY_AFTER_SUBMISSION", sub, null, null, true, 5, 0);
        assertEquals(LocalDate.of(2027, 2, 4), ext.standardLwd);
        assertEquals(5, ext.leaveExtensionDays);

        // DEATH_IN_SERVICE auto-waives notice
        NoticeEngine.NoticeComputation death = NoticeEngine.compute(
                "DEATH_IN_SERVICE", 90, "DAY_AFTER_SUBMISSION", sub, null, sub, false, 0, 0);
        assertEquals(0, death.policyNoticeDays);
        assertEquals(0, death.buyoutRecoveryDays);

        // Working-day SLA skipping Sundays
        LocalDate slaDue = NoticeEngine.addWorkingDays(LocalDate.of(2026, 12, 12), 5, Collections.singletonList("SUNDAY"));
        assertEquals(LocalDate.of(2026, 12, 18), slaDue);
    }

    @Test
    public void testRoleNormalizationAndR41Support() {
        assertEquals("IT_MANAGER", Hrm07SecurityContext.normalizeRole("R41"));
        assertEquals("IT_MANAGER", Hrm07SecurityContext.normalizeRole("it_manager"));
        assertEquals("CANDIDATE", Hrm07SecurityContext.normalizeRole("R40"));
        assertTrue(Hrm07SecurityContext.HARD_DENIED_ROLES.contains("CANDIDATE"));
        assertEquals("REGISTRAR", Hrm07SecurityContext.normalizeRole("R31"));
        assertEquals("HOSTEL_WARDEN", Hrm07SecurityContext.normalizeRole("R22"));
        assertEquals("IAM_OPERATOR", Hrm07SecurityContext.normalizeRole("R38"));
    }

    @Test
    public void testRfc7807ProblemJsonAndSecurityMasker() {
        String raw = "Failed for Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjMifQ.abcdef123456 otp=987654 email user@example.com";
        String problem = ProblemJson.build(403, "SOD_VIOLATION", "Forbidden", raw, "/api/v1/hrm/07/cases/1", "corr-1");
        Map<String, Object> parsed = JsonUtil.parseObject(problem);
        assertEquals(403L, ((Number) parsed.get("status")).longValue());
        assertEquals("SOD_VIOLATION", parsed.get("code"));
        assertEquals("corr-1", parsed.get("correlationId"));
        String detail = String.valueOf(parsed.get("detail"));
        assertFalse(detail.contains("987654"));
        assertFalse(detail.contains("user@example.com"));
        assertFalse(detail.contains("eyJhbGci"));

        String code = Hrm07SecurityMasker.generateHighEntropyCode();
        assertTrue("Verification code must be >= 32 chars (>=192-bit)", code.length() >= 32);
    }

    @Test
    public void testZeroSpringKafkaRedisInPomAndOpenApiExists() throws Exception {
        String pom = new String(Files.readAllBytes(Paths.get("pom.xml")), StandardCharsets.UTF_8);
        assertFalse("Zero Spring Boot in HRM-07 pom.xml", pom.toLowerCase().contains("spring-boot"));
        assertFalse("Zero Kafka in HRM-07 pom.xml", pom.toLowerCase().contains("kafka"));
        assertFalse("Zero Redis in HRM-07 pom.xml", pom.toLowerCase().contains("redis"));
        assertTrue("openapi.yaml must exist at G3", Files.exists(Paths.get("openapi.yaml")));
    }
}
