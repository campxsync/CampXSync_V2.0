package com.campx.hrm.analytics;

import com.campx.hrm.analytics.domain.TierProjectionMasker;
import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.service.Hrm08WorkflowService;
import com.campx.hrm.analytics.util.ProblemJson;
import org.junit.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

/**
 * Unit tests for US-017 (Tier A1-A4 DTO response projection & field masking)
 * and semantic error codes (D_RBAC_M12_VIOLATION vs TIER_VIOLATION) across all HRM-08 roles.
 */
public class Hrm08TierProjectionUnitTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID COLLEGE_A = UUID.randomUUID();
    private static final UUID DEPT_A = UUID.randomUUID();

    private Hrm08SecurityContext ctx(String role, UUID collegeId, UUID deptId, UUID empId) {
        return new Hrm08SecurityContext(TENANT, UUID.randomUUID(), empId, collegeId, deptId, role, "", "unit-g4");
    }

    @Test
    public void r04CollegeAdminSeesStrictlyA1IncludingOverallAttritionAndBlockedFromM12AndA3() {
        Hrm08SecurityContext r04 = ctx("COLLEGE_ADMIN", COLLEGE_A, null, null);
        assertEquals("A1", TierProjectionMasker.maxAllowedTier(r04));

        // Allowed: overall college attrition (OD-16)
        TierProjectionMasker.assertMetricAccess(r04, "ATTRITION_RATE_ANNUAL", "COLLEGE", "collegeId");

        // Blocked D_RBAC_M12_VIOLATION: compensation & appraisal
        assertApiError(403, "D_RBAC_M12_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r04, "COMPENSATION_COST_BAND", "COLLEGE", "collegeId"));
        assertApiError(403, "D_RBAC_M12_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r04, "APPRAISAL_RATING_DIST", "COLLEGE", "collegeId"));

        // Blocked TIER_VIOLATION: dept attrition & exit reasons
        assertApiError(403, "TIER_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r04, "ATTRITION_RATE_ANNUAL", "DEPARTMENT", "departmentId"));
        assertApiError(403, "TIER_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r04, "EXIT_REASON_DIST", "COLLEGE", "exitReasonCategory"));
    }

    @Test
    public void r08HodAllowedOwnDeptAppraisalBlockedFromInstAppraisalCompAndDeptAttrition() {
        Hrm08SecurityContext r08 = ctx("HOD", COLLEGE_A, DEPT_A, null);
        assertEquals("A2", TierProjectionMasker.maxAllowedTier(r08));

        // Allowed: own-department appraisal (OD-07 DECIDED)
        TierProjectionMasker.assertMetricAccess(r08, "APPRAISAL_COMPLETION_PCT", "DEPARTMENT", "departmentId");
        TierProjectionMasker.assertMetricAccess(r08, "APPRAISAL_RATING_DIST", "DEPARTMENT", "departmentId");

        // Blocked D_RBAC_M12_VIOLATION: institution-wide appraisal & compensation
        assertApiError(403, "D_RBAC_M12_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r08, "APPRAISAL_RATING_DIST", "INSTITUTION", "ALL"));
        assertApiError(403, "D_RBAC_M12_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r08, "COMPENSATION_COST_BAND", "DEPARTMENT", "departmentId"));

        // Blocked TIER_VIOLATION: department attrition & exit reasons
        assertApiError(403, "TIER_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r08, "ATTRITION_RATE_ANNUAL", "DEPARTMENT", "departmentId"));
        assertApiError(403, "TIER_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r08, "EXIT_REASON_DIST", "DEPARTMENT", "exitReasonCategory"));
    }

    @Test
    public void r29ReportUserExplicitlyExcludedFromAppraisalAtAnyLevelAndA3() {
        Hrm08SecurityContext r29 = ctx("REPORT_USER", COLLEGE_A, null, null);
        assertEquals("A2", TierProjectionMasker.maxAllowedTier(r29));

        // Allowed: A1 overall attrition & operational metrics
        TierProjectionMasker.assertMetricAccess(r29, "HEADCOUNT_ACTIVE", "COLLEGE", "collegeId");
        TierProjectionMasker.assertMetricAccess(r29, "ATTRITION_RATE_ANNUAL", "COLLEGE", "collegeId");

        // Blocked TIER_VIOLATION: appraisal at ANY level (even DEPARTMENT) & A3
        assertApiError(403, "TIER_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r29, "APPRAISAL_COMPLETION_PCT", "DEPARTMENT", "departmentId"));
        assertApiError(403, "TIER_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r29, "APPRAISAL_RATING_DIST", "INSTITUTION", "ALL"));
        assertApiError(403, "TIER_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r29, "COMPENSATION_COST_BAND", "INSTITUTION", "ALL"));
        assertApiError(403, "TIER_VIOLATION", () ->
                TierProjectionMasker.assertMetricAccess(r29, "ATTRITION_RATE_ANNUAL", "DEPARTMENT", "departmentId"));
    }

    @Test
    public void dtoProjectionStripsForbiddenPiiAndOutOfTierRowsAndNullsSuppressedValues() {
        Hrm08SecurityContext r29 = ctx("REPORT_USER", COLLEGE_A, null, null);
        List<Map<String, Object>> raw = new ArrayList<Map<String, Object>>();

        Map<String, Object> okRow = new LinkedHashMap<String, Object>();
        okRow.put("kpiCode", "HEADCOUNT_ACTIVE");
        okRow.put("sensitivityTier", "A1");
        okRow.put("scopeLevel", "COLLEGE");
        okRow.put("cohortSize", Integer.valueOf(25));
        okRow.put("metricValue", BigDecimal.valueOf(25));
        okRow.put("suppressionStatus", "VISIBLE");
        okRow.put("pan", "ABCDE1234F"); // must be stripped
        okRow.put("appraisalComment", "confidential"); // must be stripped
        raw.add(okRow);

        Map<String, Object> suppRow = new LinkedHashMap<String, Object>();
        suppRow.put("kpiCode", "GENDER_DIVERSITY_PCT");
        suppRow.put("sensitivityTier", "A1");
        suppRow.put("scopeLevel", "COLLEGE");
        suppRow.put("cohortSize", Integer.valueOf(3));
        suppRow.put("metricValue", BigDecimal.valueOf(12.5));
        suppRow.put("suppressionStatus", "K_SUPPRESSED");
        raw.add(suppRow);

        Map<String, Object> appraisalRow = new LinkedHashMap<String, Object>();
        appraisalRow.put("kpiCode", "APPRAISAL_COMPLETION_PCT");
        appraisalRow.put("sensitivityTier", "A2");
        appraisalRow.put("scopeLevel", "DEPARTMENT");
        appraisalRow.put("suppressionStatus", "VISIBLE");
        raw.add(appraisalRow);

        Map<String, Object> a3Row = new LinkedHashMap<String, Object>();
        a3Row.put("kpiCode", "COMPENSATION_COST_BAND");
        a3Row.put("sensitivityTier", "A3");
        a3Row.put("scopeLevel", "INSTITUTION");
        a3Row.put("suppressionStatus", "VISIBLE");
        raw.add(a3Row);

        List<Map<String, Object>> projected = TierProjectionMasker.projectAggregateRows(r29, raw);
        assertEquals(2, projected.size());
        assertFalse(projected.get(0).containsKey("pan"));
        assertFalse(projected.get(0).containsKey("appraisalComment"));
        assertNull(projected.get(1).get("cohortSize"));
        assertNull(projected.get(1).get("metricValue"));
    }

    @Test
    public void statutoryCodeAliasesNormalizeCanonically() {
        assertEquals("STATUTORY_AISHE_FACULTY", Hrm08WorkflowService.normalizeStatutoryCode("AISHE"));
        assertEquals("STATUTORY_NIRF_FACULTY", Hrm08WorkflowService.normalizeStatutoryCode("NIRF_FACULTY"));
        assertEquals("STATUTORY_NAAC_CRITERION_2_6", Hrm08WorkflowService.normalizeStatutoryCode("NAAC"));
        assertEquals("STATUTORY_PF_ESI_PT_SUMMARY", Hrm08WorkflowService.normalizeStatutoryCode("PF-ESI-PT"));
    }

    private static void assertApiError(int expectedStatus, String expectedCode, Runnable action) {
        try {
            action.run();
            fail("Expected ApiException " + expectedStatus + " " + expectedCode);
        } catch (ProblemJson.ApiException ex) {
            assertEquals(expectedStatus, ex.getStatus());
            assertEquals(expectedCode, ex.getCode());
        }
    }
}
