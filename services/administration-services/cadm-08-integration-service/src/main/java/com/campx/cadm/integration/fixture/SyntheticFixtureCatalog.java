package com.campx.cadm.integration.fixture;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Isolated non-production fixtures (US-012 / US-053).
 * Never appear in the real catalogue when the test profile is off.
 */
public final class SyntheticFixtureCatalog {

    public static final String IMPORT_REQUEST = "CADM08_TEST_SYNTHETIC_IMPORT_REQUEST";
    public static final String DESTINATION_RESPONSE = "CADM08_TEST_SYNTHETIC_DESTINATION_RESPONSE";
    public static final String EXPORT_CONTRACT = "CADM08_TEST_SYNTHETIC_EXPORT_CONTRACT";

    public static final String BANNER = "TEST FIXTURE - SYNTHETIC DATA (non-production profile only)";

    private SyntheticFixtureCatalog() {
    }

    public static List<Map<String, Object>> listFixtures() {
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        items.add(fixture(IMPORT_REQUEST, "IMPORT", "Synthetic import request for automated tests"));
        items.add(fixture(DESTINATION_RESPONSE, "DESTINATION", "Synthetic destination acceptance/rejection envelope"));
        items.add(fixture(EXPORT_CONTRACT, "EXPORT", "Synthetic export contract stub (policy still blocked)"));
        return Collections.unmodifiableList(items);
    }

    public static boolean isFixtureCode(String code) {
        return IMPORT_REQUEST.equals(code)
                || DESTINATION_RESPONSE.equals(code)
                || EXPORT_CONTRACT.equals(code);
    }

    private static Map<String, Object> fixture(String code, String kind, String summary) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("code", code);
        m.put("kind", kind);
        m.put("summary", summary);
        m.put("synthetic", Boolean.TRUE);
        m.put("banner", BANNER);
        return m;
    }
}
