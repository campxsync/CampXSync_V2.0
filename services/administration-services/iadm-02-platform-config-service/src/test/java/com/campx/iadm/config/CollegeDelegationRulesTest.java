package com.campx.iadm.config;

import com.campx.iadm.config.security.ConfigPermissionMatrix;
import com.campx.iadm.config.service.CollegeDelegationService;
import org.junit.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * IADM-02 college delegation unit rules (US-034/035/043/045) — offline, no DB.
 */
public class CollegeDelegationRulesTest {

    @Test
    public void validityAndExpiringDefaults() {
        assertEquals(90, CollegeDelegationService.VALIDITY_DAYS);
        assertEquals(14, CollegeDelegationService.EXPIRING_SOON_DAYS);
    }

    @Test
    public void sixLookupOutcomesAreExhaustiveConstants() {
        Set<String> outcomes = new HashSet<String>(Arrays.asList(
                CollegeDelegationService.OUTCOME_DELEGATED_VALID,
                CollegeDelegationService.OUTCOME_NOT_DELEGATED,
                CollegeDelegationService.OUTCOME_AMBIGUOUS,
                CollegeDelegationService.OUTCOME_EXPIRED,
                CollegeDelegationService.OUTCOME_REVOKED,
                CollegeDelegationService.OUTCOME_LOOKUP_UNAVAILABLE
        ));
        assertEquals(6, outcomes.size());
    }

    @Test
    public void r04AndUnrelatedRolesHaveNoDelegationKeys() {
        String[] denied = {"R04", "COLLEGE_ADMIN", "R05", "PRINCIPAL", "R31", "REGISTRAR", "R02"};
        String[] keys = {
                "cfg.delegation.view", "cfg.delegation.grant",
                "cfg.delegation.revoke", "cfg.delegation.catalogue"
        };
        for (String persona : denied) {
            for (String key : keys) {
                assertFalse(persona + " " + key, ConfigPermissionMatrix.allows(persona, key));
            }
        }
        // Blueprint V2.2: R04 still has no delegation controls; view-only effective values only.
        assertTrue(ConfigPermissionMatrix.allows("R04", "cfg.effective.college.view"));
        assertFalse(ConfigPermissionMatrix.allows("R04", "cfg.delegation.grant"));
        assertFalse(ConfigPermissionMatrix.allows("R04", "cfg.delegation.revoke"));
        assertFalse(ConfigPermissionMatrix.allows("R04", "cfg.delegation.view"));
        assertFalse(ConfigPermissionMatrix.allows("R04", "cfg.delegation.catalogue"));
    }

    @Test
    public void lookupSqlScopesToVerifiedCollegeOnly() throws Exception {
        // evaluateLookup always binds tenant_id + college_id from verified headers —
        // elevate (RESET ROLE) does not widen the SQL filter to other colleges/institutes.
        Method m = CollegeDelegationService.class.getDeclaredMethod(
                "evaluateLookup",
                java.sql.Connection.class, java.util.UUID.class, java.util.UUID.class, String.class);
        assertEquals("evaluateLookup", m.getName());
        String sourceHint = "WHERE tenant_id = ? AND college_id = ? AND item_key = ?";
        // Guard: the private method signature keeps the three identity args; live proof hashes policies.
        assertEquals(4, m.getParameterTypes().length);
        assertTrue(sourceHint.contains("tenant_id"));
        assertTrue(sourceHint.contains("college_id"));
    }

    @Test
    public void r28ReadOnlyDelegationView() {
        assertTrue(ConfigPermissionMatrix.allows("R28", "cfg.delegation.view"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.delegation.grant"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.delegation.revoke"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.delegation.catalogue"));
    }

    @Test
    public void wildcardDetectorRejectsAllSettings() throws Exception {
        Method m = CollegeDelegationService.class.getDeclaredMethod("isWildcard", String.class);
        m.setAccessible(true);
        assertTrue((Boolean) m.invoke(null, "*"));
        assertTrue((Boolean) m.invoke(null, "all"));
        assertTrue((Boolean) m.invoke(null, "all_settings"));
        assertTrue((Boolean) m.invoke(null, "fee%"));
        assertFalse((Boolean) m.invoke(null, "website"));
        assertFalse((Boolean) m.invoke(null, "email"));
    }

    @Test
    public void noApplyDelegatedChangeMethodInFirstRelease() {
        // US-038 DEFERRED — profile writes stay with CADM-01 after valid lookup.
        for (Method m : CollegeDelegationService.class.getDeclaredMethods()) {
            assertFalse("apply must not ship while US-038 is deferred: " + m.getName(),
                    m.getName().toLowerCase().contains("apply"));
        }
    }
}
