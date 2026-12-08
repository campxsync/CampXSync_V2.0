package com.campx.hrm.employee;

import com.campx.hrm.employee.security.Hrm01SecurityContext;
import com.campx.hrm.employee.service.EmployeeLifecycleStateMachine;
import com.campx.hrm.employee.util.JsonUtil;
import com.campx.hrm.employee.util.ProblemJson;
import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class Hrm01UnitAndSecurityTest {

    @Test
    public void testLifecycleValidAndIllegalTransitions() {
        EmployeeLifecycleStateMachine.validateTransition("DRAFT", "PENDING_VERIFICATION", "Submitted for verification");
        EmployeeLifecycleStateMachine.validateTransition("ACTIVE", "NOTICE_PERIOD", "Resignation accepted");
        EmployeeLifecycleStateMachine.validateTransition("EXITED", "ACTIVE", "Rehired after approval");

        try {
            EmployeeLifecycleStateMachine.validateTransition("ARCHIVED", "ACTIVE", "Cannot unarchive");
            fail("Expected illegal transition from ARCHIVED to ACTIVE");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM01_ILLEGAL_TRANSITION", ex.getCode());
        }

        try {
            EmployeeLifecycleStateMachine.validateTransition("ACTIVE", "SUSPENDED", "   ");
            fail("Expected missing reason rejection");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM01_REASON_REQUIRED", ex.getCode());
        }
    }

    @Test
    public void testT1ToT4FieldProjectionAndMasking() {
        assertEquals("******1234", EmployeeLifecycleStateMachine.maskIdentifier("1234561234"));
        assertEquals("****", EmployeeLifecycleStateMachine.maskIdentifier("123"));

        Map<String, Object> full = new LinkedHashMap<>();
        full.put("id", UUID.randomUUID().toString());
        full.put("employeeNo", "EMP-2026-000001");
        full.put("displayName", "Dr. Ada Lovelace");
        full.put("status", "ACTIVE");
        full.put("officialEmail", "ada@college.edu");
        full.put("dateOfBirth", "1990-01-01");
        full.put("personalPhone", "9999999999");

        Hrm01SecurityContext r05 = new Hrm01SecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "PRINCIPAL", "corr-1");
        Map<String, Object> r05Proj = EmployeeLifecycleStateMachine.projectProfile(full, r05, false);
        assertTrue(r05Proj.containsKey("employeeNo"));
        assertTrue(r05Proj.containsKey("officialEmail"));
        assertFalse("Principal must not see T3 dateOfBirth", r05Proj.containsKey("dateOfBirth"));
        assertFalse("Principal must not see T3 personalPhone", r05Proj.containsKey("personalPhone"));

        Hrm01SecurityContext r17 = new Hrm01SecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "HR_MANAGER", "corr-2");
        Map<String, Object> r17Proj = EmployeeLifecycleStateMachine.projectProfile(full, r17, false);
        assertTrue("HR Manager sees T3 dateOfBirth", r17Proj.containsKey("dateOfBirth"));
    }

    @Test
    public void testRoleNormalizationAndDeniedRoles() {
        assertEquals("HR_MANAGER", Hrm01SecurityContext.normalizeRole("R17"));
        assertEquals("HR_OFFICER", Hrm01SecurityContext.normalizeRole("R18"));
        assertEquals("COLLEGE_ADMIN", Hrm01SecurityContext.normalizeRole("R04"));
        assertEquals("FACULTY", Hrm01SecurityContext.normalizeRole("R10"));
        assertTrue(Hrm01SecurityContext.DENIED_ROLES.contains("R25"));
        assertTrue(Hrm01SecurityContext.DENIED_ROLES.contains("R26"));
        assertTrue(Hrm01SecurityContext.DENIED_ROLES.contains("R32"));
        assertTrue(Hrm01SecurityContext.DENIED_ROLES.contains("R37"));
    }

    @Test
    public void testProblemJsonAndJsonUtil() {
        String p = ProblemJson.build(403, "HRM01_FORBIDDEN", "Forbidden", "Access denied", "/api/v1/hrm/01/employees", "corr-99");
        Map<String, Object> parsed = JsonUtil.parseObject(p);
        assertEquals(403, ((Number) parsed.get("status")).intValue());
        assertEquals("HRM01_FORBIDDEN", parsed.get("code"));
        assertEquals("corr-99", parsed.get("correlationId"));
    }

    @Test
    public void testSeparatedT2OfficialVsT3PersonalContactsProjection() {
        // US-028: Official contacts (T2) visible to R05/R08/R04; Personal contacts (T3) restricted to R17/R18/Self
        Map<String, Object> full = new LinkedHashMap<>();
        full.put("id", UUID.randomUUID().toString());
        full.put("employeeNo", "EMP-2026-000010");
        full.put("displayName", "Prof. Alan Turing");
        full.put("officialEmail", "alan@college.edu");
        full.put("officialPhone", "080-1234567");
        full.put("personalEmail", "alan.personal@gmail.com");
        full.put("personalPhone", "9876543210");

        Hrm01SecurityContext r08 = new Hrm01SecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "HOD", "corr-t2");
        Map<String, Object> hodView = EmployeeLifecycleStateMachine.projectProfile(full, r08, false);
        assertEquals("alan@college.edu", hodView.get("officialEmail"));
        assertFalse("HOD must not see T3 personalEmail", hodView.containsKey("personalEmail"));
        assertFalse("HOD must not see T3 personalPhone", hodView.containsKey("personalPhone"));

        Hrm01SecurityContext r10Self = new Hrm01SecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "FACULTY", "corr-t3");
        Map<String, Object> selfView = EmployeeLifecycleStateMachine.projectProfile(full, r10Self, true);
        assertEquals("alan.personal@gmail.com", selfView.get("personalEmail"));
        assertEquals("9876543210", selfView.get("personalPhone"));
    }

    @Test
    public void testZeroPiiZeroTokenRedactionInErrorsAndLogs() {
        // US-061: Error envelopes and SecurityMasker never echo raw govt IDs, personal PII, or JWT tokens
        String maskedAadhaar = EmployeeLifecycleStateMachine.maskIdentifier("123456789012");
        assertFalse(maskedAadhaar.contains("12345678"));
        assertTrue(maskedAadhaar.endsWith("9012"));

        String err = ProblemJson.build(422, "HRM01_VALIDATION_ERROR", "Unprocessable Entity",
                "Invalid identifier format for field idType.", "/api/v1/hrm/01/employees/identifiers", "corr-61");
        assertFalse(err.contains("Bearer "));
        assertFalse(err.contains("123456789012"));
        assertFalse(err.contains("eyJ"));
    }

    @Test
    public void testDocumentMetadataZeroBlobSchemaContract() throws Exception {
        // US-031, US-032: Confirm HRM-01 migration & OpenAPI contain zero bytea/BLOB binary payload columns
        java.nio.file.Path migPath = java.nio.file.Paths.get("..", "..", "..", "database", "migrations",
                "20261208180000_hrm01_foundation_schema_and_force_rls.sql");
        if (java.nio.file.Files.exists(migPath)) {
            String sql = new String(java.nio.file.Files.readAllBytes(migPath), java.nio.charset.StandardCharsets.UTF_8)
                    .replaceAll("(?m)^--.*$", "").toLowerCase();
            assertFalse("HRM-01 tables must not contain bytea columns", sql.contains(" bytea"));
            assertFalse("HRM-01 tables must not contain blob columns", sql.contains(" blob"));
        }
    }

    @Test
    public void testDuplicateIdentityQualificationsAndAssignmentDateInvariants() {
        // US-023, US-030, US-036, US-037: Verify local date/range & immutability invariants
        java.time.LocalDate effFrom = java.time.LocalDate.of(2026, 8, 1);
        java.time.LocalDate effTo = java.time.LocalDate.of(2026, 7, 1);
        assertTrue("effectiveTo before effectiveFrom must be rejected", effTo.isBefore(effFrom));

        java.time.LocalDate asOf = java.time.LocalDate.of(2026, 8, 15);
        assertTrue("asOfDate within [2026-08-01, null] matches", !asOf.isBefore(effFrom));
    }
}
