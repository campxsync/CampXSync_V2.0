package com.campx.hrm.attendance;

import com.campx.hrm.attendance.integration.NotificationAdapter;
import com.campx.hrm.attendance.security.Hrm03SecurityContext;
import com.campx.hrm.attendance.service.AttendanceCalculationEngine;
import com.campx.hrm.attendance.util.ProblemJson;
import com.campx.logger.context.SecurityMasker;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacVerifier;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

import static org.junit.Assert.*;

public class Hrm03UnitAndSecurityTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Before
    public void resetAuthProp() {
        System.setProperty("campx.internal.auth.enabled", "false");
    }

    @Test
    public void testCrossMidnightShiftAttributionAndCalculation() {
        LocalTime shiftStart = LocalTime.of(22, 0);
        LocalTime cutoff = LocalTime.of(12, 0);
        Instant punchOut = Instant.parse("2026-12-10T00:30:00Z"); // 06:00 IST on Dec 10
        LocalDate attributed = AttendanceCalculationEngine.resolveAttendanceDate(punchOut, IST, true, shiftStart, cutoff);
        assertEquals(LocalDate.of(2026, 12, 9), attributed);

        Instant punchIn = Instant.parse("2026-12-09T16:30:00Z"); // 22:00 IST on Dec 9
        AttendanceCalculationEngine.CalculationResult res = AttendanceCalculationEngine.calculate(
                attributed, IST, shiftStart, LocalTime.of(6, 0), true, 60, 15, 15, 15, 240, 420, true, 420,
                false, false, false, null, false,
                Collections.singletonList(new AttendanceCalculationEngine.PunchPair(punchIn, punchOut)));
        assertEquals("PRESENT", res.primaryStatus);
        assertEquals(420, res.workedMinutes);
    }

    @Test
    public void testOrthogonalFlagsAndMultiplePunchPairs() {
        LocalDate d = LocalDate.of(2026, 12, 9);
        Instant in1 = Instant.parse("2026-12-09T04:00:00Z"); // 09:30 IST (30m late)
        Instant out1 = Instant.parse("2026-12-09T07:30:00Z"); // 13:00 IST (210m)
        Instant in2 = Instant.parse("2026-12-09T08:30:00Z"); // 14:00 IST
        Instant out2 = Instant.parse("2026-12-09T14:00:00Z"); // 19:30 IST (330m)
        AttendanceCalculationEngine.CalculationResult res = AttendanceCalculationEngine.calculate(
                d, IST, LocalTime.of(9, 0), LocalTime.of(17, 0), false, 60, 15, 15, 15, 240, 450, true, 450,
                false, false, false, null, true,
                Arrays.asList(
                        new AttendanceCalculationEngine.PunchPair(in1, out1),
                        new AttendanceCalculationEngine.PunchPair(in2, out2)
                ));
        assertEquals("PRESENT", res.primaryStatus);
        assertEquals(480, res.workedMinutes);
        assertEquals(30, res.lateMinutes);
        assertEquals(30, res.overtimeMinutes);
        assertTrue(res.conditionFlags.contains("LATE"));
        assertTrue(res.conditionFlags.contains("OVERTIME"));
        assertTrue(res.conditionFlags.contains("REGULARIZED"));
    }

    @Test
    public void testHolidayWorkPreservesWorkedMinutes() {
        LocalDate d = LocalDate.of(2026, 12, 25);
        Instant in1 = Instant.parse("2026-12-25T04:00:00Z");
        Instant out1 = Instant.parse("2026-12-25T08:00:00Z");
        AttendanceCalculationEngine.CalculationResult res = AttendanceCalculationEngine.calculate(
                d, IST, LocalTime.of(9, 0), LocalTime.of(17, 0), false, 0, 15, 15, 15, 240, 480, false, 480,
                true, false, false, null, false,
                Collections.singletonList(new AttendanceCalculationEngine.PunchPair(in1, out1)));
        assertEquals("HOLIDAY", res.primaryStatus);
        assertEquals(240, res.workedMinutes);
    }

    @Test(expected = ProblemJson.ApiException.class)
    public void testCheckoutBeforeCheckinThrowsConflict() {
        LocalDate d = LocalDate.of(2026, 12, 9);
        AttendanceCalculationEngine.calculate(
                d, IST, LocalTime.of(9, 0), LocalTime.of(17, 0), false, 0, 15, 15, 15, 240, 480, false, 480,
                false, false, false, null, false,
                Collections.singletonList(new AttendanceCalculationEngine.PunchPair(
                        Instant.parse("2026-12-09T09:00:00Z"),
                        Instant.parse("2026-12-09T08:00:00Z"))));
    }

    @Test(expected = ProblemJson.ApiException.class)
    public void testIllegalDailyTransitionRejected() {
        AttendanceCalculationEngine.assertDailyTransition("FINALIZED", "CHECKED_IN");
    }

    @Test(expected = ProblemJson.ApiException.class)
    public void testIllegalRegularizationTransitionRejected() {
        AttendanceCalculationEngine.assertRegularizationTransition("REJECTED", "APPROVED");
    }

    @Test
    public void testPrecedenceOrder() {
        assertTrue(AttendanceCalculationEngine.scopePrecedenceRank("EMPLOYEE") < AttendanceCalculationEngine.scopePrecedenceRank("DEPARTMENT_EMP_TYPE"));
        assertTrue(AttendanceCalculationEngine.scopePrecedenceRank("DEPARTMENT_EMP_TYPE") < AttendanceCalculationEngine.scopePrecedenceRank("DEPARTMENT"));
        assertTrue(AttendanceCalculationEngine.scopePrecedenceRank("DEPARTMENT") < AttendanceCalculationEngine.scopePrecedenceRank("COLLEGE"));
        assertTrue(AttendanceCalculationEngine.scopePrecedenceRank("COLLEGE") < AttendanceCalculationEngine.scopePrecedenceRank("INSTITUTION"));
    }

    @Test
    public void testDeniedRolesAndDualSecretHmacRotation() {
        assertEquals("HR_MANAGER", Hrm03SecurityContext.normalizeRole("R17"));
        assertEquals("AUDITOR", Hrm03SecurityContext.normalizeRole("R28"));
        assertEquals("REGISTRAR", Hrm03SecurityContext.normalizeRole("R31"));
        assertTrue(Hrm03SecurityContext.DENIED_ROLES.contains("R25"));
        assertTrue(Hrm03SecurityContext.DENIED_ROLES.contains("R02"));

        // US-081: Dual-secret HMAC rotation
        String prevSecret = "old-secret-key-123";
        String curSecret = "new-secret-key-456";
        GatewayHmacVerifier verifier = new GatewayHmacVerifier(true, curSecret, prevSecret, 300);

        String ts = String.valueOf(System.currentTimeMillis() / 1000L);
        String userId = UUID.randomUUID().toString();
        String tenantId = UUID.randomUUID().toString();
        String sha = GatewayHmacProtocol.sha256Hex(new byte[0]);
        String canonical = GatewayHmacProtocol.buildCanonicalPayload(ts, "GET", "/api/v1/hrm/03/records", userId, tenantId, sha);
        String prevSig = GatewayHmacProtocol.calculateHmac(canonical, prevSecret);

        Headers headers = new Headers();
        headers.add(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
        headers.add(GatewayHmacProtocol.HEADER_USER_ID, userId);
        headers.add(GatewayHmacProtocol.HEADER_TENANT_ID, tenantId);
        headers.add(GatewayHmacProtocol.HEADER_USER_ROLE, "FACULTY");
        headers.add(GatewayHmacProtocol.HEADER_SIGNATURE, prevSig);

        HttpExchange exchange = new HttpExchange() {
            @Override public Headers getRequestHeaders() { return headers; }
            @Override public Headers getResponseHeaders() { return new Headers(); }
            @Override public java.net.URI getRequestURI() { return null; }
            @Override public String getRequestMethod() { return "GET"; }
            @Override public com.sun.net.httpserver.HttpContext getHttpContext() { return null; }
            @Override public void close() {}
            @Override public InputStream getRequestBody() { return new ByteArrayInputStream(new byte[0]); }
            @Override public OutputStream getResponseBody() { return new ByteArrayOutputStream(); }
            @Override public void sendResponseHeaders(int rCode, long responseLength) {}
            @Override public java.net.InetSocketAddress getRemoteAddress() { return null; }
            @Override public int getResponseCode() { return 0; }
            @Override public java.net.InetSocketAddress getLocalAddress() { return null; }
            @Override public String getProtocol() { return "HTTP/1.1"; }
            @Override public Object getAttribute(String name) { return null; }
            @Override public void setAttribute(String name, Object value) {}
            @Override public void setStreams(InputStream i, OutputStream o) {}
            @Override public com.sun.net.httpserver.HttpPrincipal getPrincipal() { return null; }
        };

        GatewayHmacVerifier.VerificationResult res = verifier.verify(exchange, "GET", "/api/v1/hrm/03/records", new byte[0]);
        assertTrue("Previous HMAC secret must succeed during rotation window", res.isSuccess());
    }

    @Test
    public void testNotificationFaultIsolationAndProblemJson() {
        NotificationAdapter adapter = new NotificationAdapter();
        adapter.setSimulateFailure(true);
        assertFalse(adapter.sendAttendanceNotification(UUID.randomUUID(), UUID.randomUUID(), "TEST", "corr-1"));

        String json = ProblemJson.build(409, "HRM03_CONFLICT", "Conflict", "Duplicate punch", "/api/v1/hrm/03/punches/check-in", "corr-1");
        assertTrue(json.contains("\"status\":409"));
        assertTrue(json.contains("HRM03_CONFLICT"));
        assertNotNull(SecurityMasker.mask("Bearer secret-token-123"));
    }

    @Test
    public void testLoadSloCalculationEngineBurst() {
        long t0 = System.nanoTime();
        LocalDate d = LocalDate.of(2026, 12, 9);
        Instant in1 = Instant.parse("2026-12-09T03:30:00Z");
        Instant out1 = Instant.parse("2026-12-09T11:30:00Z");
        for (int i = 0; i < 1000; i++) {
            AttendanceCalculationEngine.calculate(
                    d, IST, LocalTime.of(9, 0), LocalTime.of(17, 0), false, 60, 15, 15, 15, 240, 420, true, 420,
                    false, false, false, null, false,
                    Collections.singletonList(new AttendanceCalculationEngine.PunchPair(in1, out1)));
        }
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
        assertTrue("1,000-employee calculation burst should finish well under 5000ms, was " + elapsedMs + "ms", elapsedMs < 5000L);
    }
}
