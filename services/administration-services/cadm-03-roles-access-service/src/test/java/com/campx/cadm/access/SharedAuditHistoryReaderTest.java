package com.campx.cadm.access;

import com.campx.cadm.access.audit.SharedAuditHistoryReader;
import org.junit.Assert;
import org.junit.Test;

public class SharedAuditHistoryReaderTest {

    @Test
    public void historySqlTargetsSharedAuditEvents() {
        Assert.assertTrue(SharedAuditHistoryReader.HISTORY_SELECT_SQL.contains("audit.events"));
        Assert.assertTrue(SharedAuditHistoryReader.HISTORY_SELECT_SQL.contains("CADM03_%"));
        Assert.assertTrue(SharedAuditHistoryReader.HISTORY_SELECT_SQL.contains("collegeId"));
    }

    @Test
    public void normalizeOutcomeMapsDenied() {
        Assert.assertEquals("blocked", SharedAuditHistoryReader.normalizeOutcome("DENIED", "DENIED", "blocked"));
    }

    @Test
    public void sodViolationCodeDocumentedInGuards() {
        Assert.assertEquals("CADM03_SOD_VIOLATION", com.campx.cadm.access.workflow.Cadm03RequestGuards.SOD_VIOLATION);
    }
}