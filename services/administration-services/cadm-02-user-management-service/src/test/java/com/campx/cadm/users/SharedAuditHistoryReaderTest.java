package com.campx.cadm.users;

import com.campx.cadm.users.audit.DurableAuditWriter;
import com.campx.cadm.users.audit.SharedAuditHistoryReader;
import com.campx.cadm.users.security.Cadm02PermissionMatrix;
import org.junit.Assert;
import org.junit.Test;

public class SharedAuditHistoryReaderTest {

    @Test
    public void historySqlTargetsSharedAuditOnly() {
        String sql = DurableAuditWriter.HISTORY_SELECT_SQL.toLowerCase();
        Assert.assertTrue(sql.contains("audit.events"));
        Assert.assertTrue(sql.contains("cadm02_%"));
        Assert.assertTrue(sql.contains("college_id") || sql.contains("collegeid"));
        Assert.assertFalse(sql.contains("cadm02_history"));
        Assert.assertFalse(sql.contains("insert "));
    }

    @Test
    public void outcomesMapToStoryVocabulary() {
        Assert.assertEquals("confirmed",
                SharedAuditHistoryReader.normalizeOutcome("SUCCESS", "SUCCESS", "outcome"));
        Assert.assertEquals("blocked",
                SharedAuditHistoryReader.normalizeOutcome("DENIED", "DENIED", "blocked"));
        Assert.assertEquals("failed",
                SharedAuditHistoryReader.normalizeOutcome("FAILED", "FAILED", "outcome"));
        Assert.assertEquals("unconfirmed",
                SharedAuditHistoryReader.normalizeOutcome("SUCCESS", "PENDING", "intent"));
    }

    @Test
    public void summaryUsesFieldNamesNotPersonalValues() {
        String s = SharedAuditHistoryReader.summarize(
                "CADM02_INVITE_OUTCOME", "fullName,email,accountCategory", "outcome");
        Assert.assertTrue(s.contains("fullName"));
        Assert.assertFalse(s.toLowerCase().contains("@"));
        Assert.assertFalse(s.toLowerCase().contains("password"));
    }

    @Test
    public void historyPermissionIsR04OnlyInMatrix() {
        Assert.assertTrue(Cadm02PermissionMatrix.canViewHistory("R04"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R05"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R08"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R31"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R03"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R28"));
    }
}
