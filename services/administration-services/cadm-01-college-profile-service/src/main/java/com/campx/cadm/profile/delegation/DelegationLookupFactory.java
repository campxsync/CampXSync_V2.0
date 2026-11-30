package com.campx.cadm.profile.delegation;

/**
 * Wires production IADM-02 lookup or the fail-closed stub.
 * Plain language: live path talks to IADM; tests can force the stub.
 */
public final class DelegationLookupFactory {

    public static final String ENV_BASE_URL = "CAMPX_IADM02_BASE_URL";
    public static final String ENV_FORCE_STUB = "CAMPX_CADM01_FORCE_UNAVAILABLE_LOOKUP";

    private DelegationLookupFactory() {
    }

    public static DelegationLookup create() {
        if ("true".equalsIgnoreCase(trim(System.getenv(ENV_FORCE_STUB)))) {
            return new UnavailableDelegationLookup();
        }
        String base = firstNonEmpty(System.getenv(ENV_BASE_URL), "http://127.0.0.1:8100");
        return new HttpIadm02DelegationLookup(base);
    }

    private static String firstNonEmpty(String a, String b) {
        if (a != null && !a.trim().isEmpty()) {
            return a.trim();
        }
        return b;
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
