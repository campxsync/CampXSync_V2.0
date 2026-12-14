package com.campx.hrm.analytics;

import com.campx.hrm.analytics.domain.CalendarResolver;
import com.campx.hrm.analytics.domain.PrivacySuppressionEngine;
import com.campx.hrm.analytics.security.Hrm08SecurityMasker;
import com.campx.hrm.analytics.util.ProblemJson;
import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Unit tests for US-010 (HMAC token & masker), US-015 (k>=5, l-diversity, complementary
 * suppression + PARENT_TOTAL_FALLBACK, differencing guard), US-016 (bounded query validator),
 * and US-045 (tenant AY/FY calendar resolver).
 */
public class Hrm08PrivacyAndCalendarUnitTest {

    @Test
    public void complementarySuppressionProtectsSingleSmallSibling() {
        PrivacySuppressionEngine engine = new PrivacySuppressionEngine();
        PrivacySuppressionEngine.SuppressionResult res = engine.suppressSiblings(
                Arrays.asList(
                        new PrivacySuppressionEngine.CellInput("DEPT_A", 3, BigDecimal.valueOf(3)),
                        new PrivacySuppressionEngine.CellInput("DEPT_B", 8, BigDecimal.valueOf(8)),
                        new PrivacySuppressionEngine.CellInput("DEPT_C", 15, BigDecimal.valueOf(15))
                ),
                5, 26, BigDecimal.valueOf(26)
        );
        assertEquals("VISIBLE", res.parentTotalStatus);
        assertEquals(Integer.valueOf(26), res.parentTotalCohort);
        assertEquals("K_SUPPRESSED", res.cells.get(0).suppressionStatus);
        assertNull(res.cells.get(0).metricValue);
        assertEquals("COMPLEMENTARY_SUPPRESSED", res.cells.get(1).suppressionStatus);
        assertNull(res.cells.get(1).metricValue);
        assertEquals("VISIBLE", res.cells.get(2).suppressionStatus);
        assertEquals(Integer.valueOf(15), res.cells.get(2).cohortSize);
    }

    @Test
    public void parentTotalFallbackTriggersWhenTooFewVisibleSiblings() {
        PrivacySuppressionEngine engine = new PrivacySuppressionEngine();
        PrivacySuppressionEngine.SuppressionResult res = engine.suppressSiblings(
                Arrays.asList(
                        new PrivacySuppressionEngine.CellInput("DEPT_A", 2, BigDecimal.valueOf(2)),
                        new PrivacySuppressionEngine.CellInput("DEPT_B", 10, BigDecimal.valueOf(10))
                ),
                5, 12, BigDecimal.valueOf(12)
        );
        assertEquals("PARENT_TOTAL_FALLBACK", res.parentTotalStatus);
        assertNull(res.parentTotalCohort);
        assertNull(res.parentTotalValue);
        assertEquals("K_SUPPRESSED", res.cells.get(0).suppressionStatus);
        assertEquals("VISIBLE", res.cells.get(1).suppressionStatus);
    }

    @Test
    public void exitReasonLDiversitySuppressesDominantOrSingleReason() {
        PrivacySuppressionEngine engine = new PrivacySuppressionEngine();

        Map<String, Integer> dominant = new LinkedHashMap<String, Integer>();
        dominant.put("COMPENSATION", Integer.valueOf(9));
        dominant.put("RELOCATION", Integer.valueOf(1));
        PrivacySuppressionEngine.SuppressionResult resDom = engine.suppressExitReasons(dominant, 5, 2, 90);
        assertEquals("L_SUPPRESSED", resDom.parentTotalStatus);
        assertNull(resDom.parentTotalCohort);

        Map<String, Integer> diverse = new LinkedHashMap<String, Integer>();
        diverse.put("COMPENSATION", Integer.valueOf(6));
        diverse.put("RELOCATION", Integer.valueOf(5));
        PrivacySuppressionEngine.SuppressionResult resOk = engine.suppressExitReasons(diverse, 5, 2, 90);
        assertEquals("VISIBLE", resOk.parentTotalStatus);
        assertEquals(Integer.valueOf(11), resOk.parentTotalCohort);
    }

    @Test
    public void crossQueryDifferencingGuardBlocksNarrowCohortDelta() {
        PrivacySuppressionEngine engine = new PrivacySuppressionEngine();
        UUID tenant = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        engine.checkAndRecordDifferencing(tenant, user, "HEADCOUNT_ACTIVE", "dept=ALL", 20, 5);
        try {
            engine.checkAndRecordDifferencing(tenant, user, "HEADCOUNT_ACTIVE", "dept=ALL&excl=X", 18, 5);
            fail("Expected DIFFERENCING_GUARD_TRIGGERED");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
            assertEquals("DIFFERENCING_GUARD_TRIGGERED", ex.getCode());
        }
    }

    @Test
    public void boundedQueryValidatorEnforcesDimensionDateSpanAndPageCaps() {
        PrivacySuppressionEngine engine = new PrivacySuppressionEngine();
        engine.validateBoundedQuery(Arrays.asList("collegeId", "cadre"),
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 50, 3, 24, 100);

        try {
            engine.validateBoundedQuery(Arrays.asList("collegeId", "campusId", "departmentId", "cadre"),
                    null, null, 50, 3, 24, 100);
            fail("Expected 422 dimensions exceeded");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
        }

        try {
            engine.validateBoundedQuery(Arrays.asList("invalidDim"), null, null, 50, 3, 24, 100);
            fail("Expected 400 invalid dimension");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(400, ex.getStatus());
        }

        try {
            engine.validateBoundedQuery(Arrays.asList("collegeId"),
                    LocalDate.of(2023, 1, 1), LocalDate.of(2026, 6, 1), 50, 3, 24, 100);
            fail("Expected 422 date span exceeded");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
        }
    }

    @Test
    public void calendarResolverAndSubjectTokenMasker() {
        assertEquals("AY-2026-27", CalendarResolver.resolvePeriodKey(LocalDate.of(2026, 6, 15), "AY", "06-01", "04-01"));
        assertEquals("AY-2025-26", CalendarResolver.resolvePeriodKey(LocalDate.of(2026, 5, 15), "AY", "06-01", "04-01"));
        assertEquals("FY-2026-27", CalendarResolver.resolvePeriodKey(LocalDate.of(2026, 4, 1), "FY", "06-01", "04-01"));
        assertEquals("FY-2025-26", CalendarResolver.resolvePeriodKey(LocalDate.of(2026, 3, 31), "FY", "06-01", "04-01"));

        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID emp = UUID.randomUUID();
        String tok1 = Hrm08SecurityMasker.deriveSubjectToken(t1, emp);
        String tok2 = Hrm08SecurityMasker.deriveSubjectToken(t2, emp);
        assertEquals(64, tok1.length());
        assertNotEquals(tok1, tok2);
        assertFalse(tok1.contains(emp.toString()));

        String masked = Hrm08SecurityMasker.maskForLog("Bearer abc.def.ghi email user@college.edu PAN ABCDE1234F");
        assertTrue(masked.contains("Bearer [REDACTED]"));
        assertTrue(masked.contains("[EMAIL_REDACTED]"));
        assertTrue(masked.contains("[ID_REDACTED]"));
    }
}
