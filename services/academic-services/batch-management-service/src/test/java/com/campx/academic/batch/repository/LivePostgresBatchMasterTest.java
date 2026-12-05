package com.campx.academic.batch.repository;

import com.campx.academic.batch.config.DatabaseConnectionManager;
import com.campx.academic.batch.config.TestEnvironmentGuard;
import com.campx.academic.batch.model.BatchModels.Batch;
import com.campx.academic.batch.security.UserSecurityContext;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Live PG list of {@code acd.batches} under {@code acd07.view*} for demo tenant.
 */
public class LivePostgresBatchMasterTest {

    private static final UUID TENANT = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID COLLEGE = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private static final UUID ACTOR = UUID.fromString("70a8ffae-b5ad-4c61-a401-16f220893df4");

    @BeforeClass
    public static void guard() {
        Assume.assumeTrue("Live PG tests require DEV JDBC", TestEnvironmentGuard.isLivePostgresEnabled());
        System.setProperty("campx.persistence.mode", "postgres");
        DatabaseConnectionManager.getInstance().initialize();
    }

    @Test
    public void listBatchesRequiresAcd07ViewAndReturnsSeedRow() {
        UserSecurityContext ctx = new UserSecurityContext(ACTOR, TENANT, COLLEGE, null, "COLLEGE_ADMIN", false);
        PostgresBatchRepository repo = new PostgresBatchRepository();
        List<Batch> batches = repo.listByTenant(ctx, 50);
        assertNotNull(batches);
        assertFalse("Expected seeded batch master row", batches.isEmpty());
        boolean found = false;
        for (Batch b : batches) {
            if ("BATCH-2026-A".equalsIgnoreCase(b.getBatchCode())) {
                found = true;
                break;
            }
        }
        assertTrue("Seed batch BATCH-2026-A must be visible under RLS", found);
    }
}
