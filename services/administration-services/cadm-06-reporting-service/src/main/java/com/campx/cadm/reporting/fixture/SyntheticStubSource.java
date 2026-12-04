package com.campx.cadm.reporting.fixture;

import com.campx.cadm.reporting.registry.ApprovedReportRegistry;
import com.campx.cadm.reporting.registry.ReportDefinition;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Isolated test-only synthetic report fixture & stub source (US-010, D-03).
 * Never seeded into real catalogue, never enabled in production.
 */
public final class SyntheticStubSource {

    public static final String REPORT_CODE = "CADM06_TEST_SYNTHETIC_REPORT";
    public static final String REPORT_TITLE = "Synthetic CADM-06 Scope Verification Report";
    public static final String BANNER = "TEST FIXTURE - SYNTHETIC DATA";
    public static final String ENV_TEST_FIXTURE = "CAMPX_CADM06_TEST_FIXTURE";
    public static final String PROP_TEST_FIXTURE = "campx.cadm06.testFixture";
    public static final String MARKER_PREFIX = "SYNTH_MARKER_CADM06_ROW_";

    private static volatile Boolean testProfileOverride;

    private SyntheticStubSource() {
    }

    public static void setTestProfileOverride(Boolean enabled) {
        testProfileOverride = enabled;
    }

    public static void clearTestProfileOverride() {
        testProfileOverride = null;
    }

    public static boolean isProductionEnvironment() {
        String nodeEnv = System.getenv("NODE_ENV");
        String campxEnv = System.getenv("CAMPX_ENV");
        String propEnv = System.getProperty("campx.env");
        return "production".equalsIgnoreCase(nodeEnv)
                || "production".equalsIgnoreCase(campxEnv)
                || "production".equalsIgnoreCase(propEnv);
    }

    public static boolean isEnabled() {
        boolean requested = false;
        if (testProfileOverride != null) {
            requested = testProfileOverride.booleanValue();
        } else {
            String prop = System.getProperty(PROP_TEST_FIXTURE);
            if (prop != null && !prop.trim().isEmpty()) {
                requested = "true".equalsIgnoreCase(prop.trim());
            } else {
                String env = System.getenv(ENV_TEST_FIXTURE);
                requested = env != null && "true".equalsIgnoreCase(env.trim());
            }
        }
        if (requested && isProductionEnvironment()) {
            throw new IllegalStateException("CADM06_FIXTURE_FORBIDDEN_IN_PROD: Synthetic test fixture cannot be enabled in production.");
        }
        return requested;
    }

    public static ReportDefinition definition() {
        Map<String, ReportDefinition.ParameterSpec> params = new LinkedHashMap<String, ReportDefinition.ParameterSpec>();
        params.put("scenario", new ReportDefinition.ParameterSpec("scenario", "STRING", false, null, null));
        params.put("academicYear", new ReportDefinition.ParameterSpec("academicYear", "STRING", false, null, null));
        params.put("maxRows", new ReportDefinition.ParameterSpec("maxRows", "INTEGER", false, Integer.valueOf(1), Integer.valueOf(200)));

        ReportDefinition def = new ReportDefinition(
                REPORT_CODE,
                REPORT_TITLE,
                "1.0-test",
                "Verify CADM-06 synchronous execution, tenant/college isolation, HOD department scope, and failure states using wholly synthetic rows.",
                new HashSet<String>(Arrays.asList("R04", "R05", "R08", "R31")),
                "Synthetic Test Stub (Non-Production)",
                "internal://synthetic-stub/cadm06-v1",
                Arrays.asList("recordRef", "departmentCode", "label", "sourceStatus"),
                "None (returns fixed synthetic rows matching authorized scope)",
                "DEPARTMENT",
                true,
                "SYNTHETIC_NON_PRODUCTION",
                1500L,
                100,
                true,
                false,
                params
        );
        ApprovedReportRegistry.validate(def);
        return def;
    }

    public static final class StubResult {
        public final String runState; // COMPLETED, FAILED, TIMED_OUT
        public final String sourceStatus; // verbatim source status or null
        public final boolean partial;
        public final String message;
        public final List<Map<String, Object>> rows;
        public final String lastRefreshedAt;

        public StubResult(String runState, String sourceStatus, boolean partial, String message,
                          List<Map<String, Object>> rows, String lastRefreshedAt) {
            this.runState = runState;
            this.sourceStatus = sourceStatus;
            this.partial = partial;
            this.message = message;
            this.rows = rows;
            this.lastRefreshedAt = lastRefreshedAt;
        }
    }

    public static StubResult execute(
            UUID collegeId,
            String roleCode,
            UUID trustedDepartmentId,
            String scenarioRaw,
            Integer maxRowsOpt) {
        String scenario = scenarioRaw == null || scenarioRaw.trim().isEmpty()
                ? "SUCCESS" : scenarioRaw.trim().toUpperCase();

        if ("SOURCE_UNAVAILABLE".equals(scenario)) {
            return new StubResult("FAILED", null, false,
                    "Source contract is currently unavailable. No database fallback attempted.",
                    Collections.<Map<String, Object>>emptyList(), null);
        }
        if ("TIMEOUT".equals(scenario)) {
            return new StubResult("TIMED_OUT", null, false,
                    "Report execution exceeded the approved timeout bound and stopped.",
                    Collections.<Map<String, Object>>emptyList(), null);
        }
        if ("OVERSIZED".equals(scenario)) {
            return new StubResult("FAILED", null, false,
                    "Report output exceeded the maximum allowed result size (100 rows) and was refused.",
                    Collections.<Map<String, Object>>emptyList(), null);
        }
        if ("NO_DATA".equals(scenario)) {
            return new StubResult("COMPLETED", "SYNTH_EMPTY", false,
                    "No report data available for the selected scope and period.",
                    Collections.<Map<String, Object>>emptyList(), "2026-12-04T12:00:00Z");
        }

        int totalRows = maxRowsOpt != null ? maxRowsOpt.intValue() : 30;
        if (totalRows > 100) {
            return new StubResult("FAILED", null, false,
                    "Report output exceeded the maximum allowed result size (100 rows) and was refused.",
                    Collections.<Map<String, Object>>emptyList(), null);
        }

        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        String deptLabel = "R08".equals(roleCode) && trustedDepartmentId != null
                ? "DEPT_" + trustedDepartmentId.toString().substring(0, 8)
                : "DEPT_SYNTH_A";

        for (int i = 1; i <= totalRows; i++) {
            if ("R08".equals(roleCode) && i % 2 == 0) {
                continue; // Only rows matching trusted HOD department
            }
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("recordRef", MARKER_PREFIX + String.format("%03d", Integer.valueOf(i)));
            row.put("collegeId", collegeId.toString());
            row.put("departmentCode", ("R08".equals(roleCode) || i % 2 == 1) ? deptLabel : "DEPT_SYNTH_B");
            row.put("label", "Synthetic Scope Verification Row " + i);
            row.put("sourceStatus", "PARTIAL".equals(scenario) ? "PARTIAL_SOURCE_DATA" : "SYNTH_ACTIVE");
            rows.add(row);
        }

        boolean partial = "PARTIAL".equals(scenario);
        String msg = partial ? "Partial result reported by source contract." : null;
        return new StubResult("COMPLETED", partial ? "PARTIAL_SOURCE_DATA" : "SYNTH_ACTIVE", partial, msg, rows, "2026-12-04T12:00:00Z");
    }
}
