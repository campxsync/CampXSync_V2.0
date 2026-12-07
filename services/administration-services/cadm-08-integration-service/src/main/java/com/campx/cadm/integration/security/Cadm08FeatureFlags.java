package com.campx.cadm.integration.security;

/**
 * Runtime switches for CADM-08 constrained V1 (defaults fail-closed).
 */
public final class Cadm08FeatureFlags {

    public static final String PROP_TEST_FIXTURE = "campx.cadm08.testFixture";
    public static final String ENV_TEST_FIXTURE = "CAMPX_CADM08_TEST_FIXTURE";
    public static final String PROP_HISTORY_SAVE = "campx.cadm08.historySave";
    public static final String ENV_HISTORY_SAVE = "CAMPX_CADM08_HISTORY_SAVE";
    public static final String PROP_REAL_FLOWS = "campx.cadm08.realFlows";
    public static final String ENV_REAL_FLOWS = "CAMPX_CADM08_REAL_FLOWS";

    private static volatile Boolean testOverrideFixture;
    private static volatile Boolean testOverrideHistory;
    private static volatile Boolean testOverrideRealFlows;

    private Cadm08FeatureFlags() {
    }

    public static void setTestOverrides(Boolean fixture, Boolean history, Boolean realFlows) {
        testOverrideFixture = fixture;
        testOverrideHistory = history;
        testOverrideRealFlows = realFlows;
    }

    public static void clearTestOverrides() {
        testOverrideFixture = null;
        testOverrideHistory = null;
        testOverrideRealFlows = null;
    }

    /** Isolated synthetic fixture profile (default off). */
    public static boolean isTestFixtureEnabled() {
        if (testOverrideFixture != null) return testOverrideFixture.booleanValue();
        return parseBool(System.getProperty(PROP_TEST_FIXTURE), System.getenv(ENV_TEST_FIXTURE), false);
    }

    /** SWITCH-OFF CADM-08 CO-17 operation-history saving (default off). */
    public static boolean isHistorySaveEnabled() {
        if (testOverrideHistory != null) return testOverrideHistory.booleanValue();
        return parseBool(System.getProperty(PROP_HISTORY_SAVE), System.getenv(ENV_HISTORY_SAVE), false);
    }

    /**
     * Real import/export/connection-test flows (default off).
     * Also requires Gateway rate-limit group for CADM-08 when enabled (US-048).
     */
    public static boolean isRealFlowsEnabled() {
        if (testOverrideRealFlows != null) return testOverrideRealFlows.booleanValue();
        return parseBool(System.getProperty(PROP_REAL_FLOWS), System.getenv(ENV_REAL_FLOWS), false);
    }

    private static boolean parseBool(String prop, String env, boolean defaultValue) {
        String raw = prop;
        if (raw == null || raw.trim().isEmpty()) raw = env;
        if (raw == null || raw.trim().isEmpty()) return defaultValue;
        return "true".equalsIgnoreCase(raw.trim()) || "1".equals(raw.trim()) || "yes".equalsIgnoreCase(raw.trim());
    }
}
