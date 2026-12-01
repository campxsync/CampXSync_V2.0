package com.campx.cadm.users;

import com.campx.cadm.users.security.HandoverGate;
import org.junit.Assert;
import org.junit.Test;

public class HandoverGateTest {

    @Test
    public void sqlUsesAuthoritativeCompletedStatusOnly() {
        String sql = HandoverGate.IS_COMPLETED_SQL;
        Assert.assertTrue(sql.contains("plat.college_cadm_handovers"));
        Assert.assertTrue(sql.contains("status = 'COMPLETED'"));
        Assert.assertTrue(sql.contains("tenant_id = ?"));
        Assert.assertTrue(sql.contains("college_id = ?"));
        Assert.assertTrue(sql.contains("deleted_at IS NULL"));
        Assert.assertFalse(sql.toLowerCase().contains("invitation"));
        Assert.assertFalse(sql.toLowerCase().contains("user_profiles"));
    }

    @Test
    public void exceptionUsesStableErrorCode() {
        HandoverGate.HandoverException ex = new HandoverGate.HandoverException(
                HandoverGate.ERROR_CODE, "blocked");
        Assert.assertEquals("CADM02_HANDOVER_REQUIRED", ex.getCode());
    }
}
