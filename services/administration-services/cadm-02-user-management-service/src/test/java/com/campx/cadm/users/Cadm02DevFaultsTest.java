package com.campx.cadm.users;

import com.campx.cadm.users.security.Cadm02DevFaults;
import org.junit.Assert;
import org.junit.Test;

import java.util.Collections;
import java.util.Map;

/** CADM-02-US-031 — DEV fault switch copy and soft/hard payloads. */
public class Cadm02DevFaultsTest {

    @Test
    public void hardErrorsUsePanel8Copy() {
        Cadm02DevFaults.FaultError wrong = Cadm02DevFaults.hardError("wrong-college");
        Assert.assertNotNull(wrong);
        Assert.assertEquals(403, wrong.status);
        Assert.assertEquals(Cadm02DevFaults.COPY_WRONG_COLLEGE, wrong.detail);

        Cadm02DevFaults.FaultError revoked = Cadm02DevFaults.hardError("revoked");
        Assert.assertEquals(Cadm02DevFaults.COPY_REVOKED, revoked.detail);

        Cadm02DevFaults.FaultError auth = Cadm02DevFaults.hardError("auth-unavailable");
        Assert.assertEquals(503, auth.status);
        Assert.assertEquals(Cadm02DevFaults.COPY_AUTH_UNAVAILABLE, auth.detail);

        Cadm02DevFaults.FaultError audit = Cadm02DevFaults.hardError("audit-unavailable");
        Assert.assertEquals(Cadm02DevFaults.COPY_AUDIT_UNAVAILABLE, audit.detail);

        Cadm02DevFaults.FaultError network = Cadm02DevFaults.hardError("network");
        Assert.assertEquals(Cadm02DevFaults.COPY_NETWORK, network.detail);
    }

    @Test
    public void softListEmptyAndNoCategories() {
        Map<String, Object> base = Collections.singletonMap("collegeId", "c1");
        Map<String, Object> empty = Cadm02DevFaults.softListPayload("empty", base);
        Assert.assertNotNull(empty);
        Assert.assertEquals("VALID_EMPTY", empty.get("emptyReason"));
        Assert.assertEquals(Cadm02DevFaults.COPY_EMPTY, empty.get("emptyDetail"));
        Assert.assertEquals(Integer.valueOf(0), empty.get("itemCount"));

        Map<String, Object> cats = Cadm02DevFaults.softListPayload("no-categories", base);
        Assert.assertEquals("NO_AUTHORISED_CATEGORIES", cats.get("emptyReason"));
        Assert.assertEquals(Cadm02DevFaults.COPY_NO_CATEGORIES, cats.get("emptyDetail"));
    }

    @Test
    public void softHistoryEmpty() {
        Map<String, Object> hist = Cadm02DevFaults.softHistoryPayload("empty",
                Collections.singletonMap("source", "audit.events"));
        Assert.assertNotNull(hist);
        Assert.assertTrue(((java.util.List<?>) hist.get("items")).isEmpty());
    }

    @Test
    public void unknownFaultIsNoOp() {
        Assert.assertNull(Cadm02DevFaults.hardError(""));
        Assert.assertNull(Cadm02DevFaults.softListPayload("loading", Collections.emptyMap()));
    }
}
