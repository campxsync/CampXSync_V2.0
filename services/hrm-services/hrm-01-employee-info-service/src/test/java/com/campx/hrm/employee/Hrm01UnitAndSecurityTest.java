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
}
