package com.campx.iadm.config;

import com.campx.iadm.config.security.ConfigPermissionMatrix;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Allowed and denied unit tests for every new cfg.* key across R01/R02/R03/R04/R28 (D3).
 */
public class ConfigPermissionMatrixTest {

    @Test
    public void everyNewKeyHasAllowAndDenyCoverage() {
        int asserts = 0;
        for (String key : ConfigPermissionMatrix.NEW_KEYS) {
            boolean sawAllow = false;
            boolean sawDeny = false;
            for (String persona : ConfigPermissionMatrix.PERSONAS) {
                boolean allowed = ConfigPermissionMatrix.allows(persona, key);
                if (allowed) {
                    sawAllow = true;
                } else {
                    sawDeny = true;
                }
                asserts++;
            }
            assertTrue("key " + key + " must have at least one allow", sawAllow);
            assertTrue("key " + key + " must have at least one deny", sawDeny);
        }
        assertEquals(ConfigPermissionMatrix.NEW_KEYS.length * ConfigPermissionMatrix.PERSONAS.length, asserts);
    }

    @Test
    public void r01AllowsAllNewKeys() {
        for (String key : ConfigPermissionMatrix.NEW_KEYS) {
            assertTrue(key, ConfigPermissionMatrix.allows("R01", key));
            assertTrue(key, ConfigPermissionMatrix.allows("SUPER_ADMIN", key));
        }
    }

    @Test
    public void r02AllowsCatalogAndDraftOnly() {
        assertTrue(ConfigPermissionMatrix.allows("R02", "cfg.catalog.view"));
        assertTrue(ConfigPermissionMatrix.allows("SYSTEM_ADMIN", "cfg.draft"));
        assertFalse(ConfigPermissionMatrix.allows("R02", "cfg.approve"));
        assertFalse(ConfigPermissionMatrix.allows("R02", "cfg.publish"));
        assertFalse(ConfigPermissionMatrix.allows("R02", "cfg.policy.draft"));
        assertFalse(ConfigPermissionMatrix.allows("R02", "cfg.consumer.read"));
    }

    @Test
    public void r03CatalogViewAndDelegationControls() {
        assertTrue(ConfigPermissionMatrix.allows("R03", "cfg.catalog.view"));
        assertTrue(ConfigPermissionMatrix.allows("R03", "cfg.delegation.view"));
        assertTrue(ConfigPermissionMatrix.allows("R03", "cfg.delegation.grant"));
        assertTrue(ConfigPermissionMatrix.allows("R03", "cfg.delegation.revoke"));
        assertFalse(ConfigPermissionMatrix.allows("INSTITUTION_ADMIN", "cfg.draft"));
        assertFalse(ConfigPermissionMatrix.allows("R03", "cfg.approve"));
        assertFalse(ConfigPermissionMatrix.allows("R03", "cfg.publish"));
        assertFalse(ConfigPermissionMatrix.allows("R03", "cfg.policy.draft"));
        assertFalse(ConfigPermissionMatrix.allows("R03", "cfg.consumer.read"));
        assertFalse(ConfigPermissionMatrix.allows("R03", "cfg.delegation.catalogue"));
    }

    @Test
    public void r04ViewOnlyEffectiveCollegeNoDelegationControls() {
        assertTrue(ConfigPermissionMatrix.allows("R04", "cfg.effective.college.view"));
        assertTrue(ConfigPermissionMatrix.allows("COLLEGE_ADMIN", "cfg.effective.college.view"));
        for (String key : ConfigPermissionMatrix.NEW_KEYS) {
            if ("cfg.effective.college.view".equals(key)) {
                continue;
            }
            assertFalse(key, ConfigPermissionMatrix.allows("R04", key));
            assertFalse(key, ConfigPermissionMatrix.allows("COLLEGE_ADMIN", key));
        }
        assertFalse(ConfigPermissionMatrix.allows("R04", "cfg.delegation.view"));
        assertFalse(ConfigPermissionMatrix.allows("R04", "cfg.delegation.grant"));
        assertFalse(ConfigPermissionMatrix.allows("R04", "cfg.delegation.revoke"));
        assertFalse(ConfigPermissionMatrix.allows("R04", "cfg.delegation.catalogue"));
    }

    @Test
    public void r28AuditorCatalogAndDelegationViewOnly() {
        assertTrue(ConfigPermissionMatrix.allows("R28", "cfg.catalog.view"));
        assertTrue(ConfigPermissionMatrix.allows("AUDITOR", "cfg.catalog.view"));
        assertTrue(ConfigPermissionMatrix.allows("R28", "cfg.delegation.view"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.draft"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.approve"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.publish"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.policy.draft"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.consumer.read"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.delegation.grant"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.delegation.revoke"));
        assertFalse(ConfigPermissionMatrix.allows("R28", "cfg.delegation.catalogue"));
    }

    @Test
    public void fullMatrixTableMatchesOwnerD3() {
        String[][] expected = {
                // key, R01, R02, R03, R04, R28
                {"cfg.catalog.view", "1", "1", "1", "0", "1"},
                {"cfg.draft", "1", "1", "0", "0", "0"},
                {"cfg.approve", "1", "0", "0", "0", "0"},
                {"cfg.publish", "1", "0", "0", "0", "0"},
                {"cfg.policy.draft", "1", "0", "0", "0", "0"},
                {"cfg.consumer.read", "1", "0", "0", "0", "0"},
                {"cfg.delegation.view", "1", "0", "1", "0", "1"},
                {"cfg.delegation.grant", "1", "0", "1", "0", "0"},
                {"cfg.delegation.revoke", "1", "0", "1", "0", "0"},
                {"cfg.delegation.catalogue", "1", "0", "0", "0", "0"},
                {"cfg.effective.college.view", "1", "0", "0", "1", "0"},
        };
        for (String[] row : expected) {
            String key = row[0];
            for (int i = 0; i < ConfigPermissionMatrix.PERSONAS.length; i++) {
                boolean want = "1".equals(row[i + 1]);
                boolean got = ConfigPermissionMatrix.allows(ConfigPermissionMatrix.PERSONAS[i], key);
                assertEquals(key + " for " + ConfigPermissionMatrix.PERSONAS[i], want, got);
            }
        }
    }
}
