package com.campx.cadm.auditcompliance.fixture;

import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Isolated test-only synthetic audit events and controls (never on real catalogue paths).
 */
public final class SyntheticFixtureSource {

    public static final String AUDIT_EVENT_CODE = "CADM07_TEST_SYNTHETIC_AUDIT_EVENT";
    public static final String CONTROL_CODE = "CADM07_TEST_SYNTHETIC_CONTROL";
    public static final String BANNER = "TEST FIXTURE - SYNTHETIC DATA";
    public static final String ENV_TEST_FIXTURE = "CAMPX_CADM07_TEST_FIXTURE";
    public static final String PROP_TEST_FIXTURE = "campx.cadm07.testFixture";
    public static final String MARKER_PREFIX = "SYNTH_MARKER_CADM07_";

    private static volatile Boolean testProfileOverride;

    private SyntheticFixtureSource() {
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
            throw new IllegalStateException("CADM07_FIXTURE_FORBIDDEN_IN_PROD: Synthetic test fixture cannot be enabled in production.");
        }
        return requested;
    }

    public static final class PagedResult {
        public final String sourceStatus;
        public final String message;
        public final List<Map<String, Object>> items;
        public final int totalItems;

        public PagedResult(String sourceStatus, String message, List<Map<String, Object>> items, int totalItems) {
            this.sourceStatus = sourceStatus;
            this.message = message;
            this.items = items;
            this.totalItems = totalItems;
        }
    }

    public static PagedResult searchAuditEvents(CollegeScopeGuard.Scope scope, String scenario, int page, int pageSize) {
        String normalized = normalizeScenario(scenario);
        if ("UNAVAILABLE".equals(normalized) || "SOURCE_UNAVAILABLE".equals(normalized)) {
            return new PagedResult("UNAVAILABLE", null, Collections.<Map<String, Object>>emptyList(), 0);
        }
        if ("EMPTY".equals(normalized) || "NO_DATA".equals(normalized)) {
            return new PagedResult("EMPTY", null, Collections.<Map<String, Object>>emptyList(), 0);
        }
        int total = 30;
        List<Map<String, Object>> all = new ArrayList<Map<String, Object>>();
        for (int i = 1; i <= total; i++) {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("eventId", AUDIT_EVENT_CODE + "_" + String.format("%03d", Integer.valueOf(i)));
            row.put("eventTime", "2026-12-07T10:" + String.format("%02d", Integer.valueOf(i % 60)) + ":00Z");
            row.put("actor", "synthetic-actor-" + i);
            row.put("action", "CADM07_SYNTH_ACTION");
            row.put("target", "resource-" + i);
            row.put("outcome", "SUCCESS");
            row.put("collegeId", scope.collegeId.toString());
            row.put("marker", MARKER_PREFIX + String.format("%03d", Integer.valueOf(i)));
            all.add(row);
        }
        return paginate(all, page, pageSize, "OK", null);
    }

    public static Map<String, Object> getAuditEvent(CollegeScopeGuard.Scope scope, String eventId) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("eventId", eventId);
        out.put("collegeId", scope.collegeId.toString());
        out.put("banner", BANNER);
        out.put("synthetic", Boolean.TRUE);
        out.put("marker", MARKER_PREFIX + "DETAIL");
        out.put("action", "CADM07_SYNTH_ACTION");
        out.put("outcome", "SUCCESS");
        out.put("note", "Synthetic shared-audit verification row (non-production).");
        return out;
    }

    public static PagedResult listControls(CollegeScopeGuard.Scope scope, String scenario, int page, int pageSize) {
        String normalized = normalizeScenario(scenario);
        if ("UNAVAILABLE".equals(normalized) || "SOURCE_UNAVAILABLE".equals(normalized)) {
            return new PagedResult("UNAVAILABLE", null, Collections.<Map<String, Object>>emptyList(), 0);
        }
        if ("EMPTY".equals(normalized) || "NO_DATA".equals(normalized)) {
            return new PagedResult("EMPTY", null, Collections.<Map<String, Object>>emptyList(), 0);
        }
        List<Map<String, Object>> all = new ArrayList<Map<String, Object>>();
        for (int i = 1; i <= 12; i++) {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("controlId", CONTROL_CODE + "_" + String.format("%02d", Integer.valueOf(i)));
            row.put("code", CONTROL_CODE);
            row.put("title", "Synthetic Control " + i);
            row.put("version", "1.0-test");
            row.put("status", "PUBLISHED_SYNTH");
            row.put("collegeId", scope.collegeId.toString());
            row.put("marker", MARKER_PREFIX + "CTL_" + String.format("%02d", Integer.valueOf(i)));
            all.add(row);
        }
        return paginate(all, page, pageSize, "OK", null);
    }

    public static Map<String, Object> getControl(CollegeScopeGuard.Scope scope, String controlId) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("controlId", controlId);
        out.put("code", CONTROL_CODE);
        out.put("title", "Synthetic Published Control");
        out.put("version", "1.0-test");
        out.put("status", "PUBLISHED_SYNTH");
        out.put("collegeId", scope.collegeId.toString());
        out.put("banner", BANNER);
        out.put("synthetic", Boolean.TRUE);
        out.put("marker", MARKER_PREFIX + "CONTROL_DETAIL");
        return out;
    }

    private static PagedResult paginate(List<Map<String, Object>> all, int page, int pageSize, String status, String message) {
        int safePage = page < 1 ? 1 : page;
        int safeSize = pageSize < 1 ? 25 : pageSize;
        int from = Math.min((safePage - 1) * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        return new PagedResult(status, message, all.subList(from, to), all.size());
    }

    private static String normalizeScenario(String scenario) {
        if (scenario == null || scenario.trim().isEmpty()) return "SUCCESS";
        return scenario.trim().toUpperCase().replace('-', '_');
    }
}