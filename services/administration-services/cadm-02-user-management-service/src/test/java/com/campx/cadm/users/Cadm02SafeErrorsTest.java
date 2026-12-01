package com.campx.cadm.users;

import com.campx.cadm.users.security.Cadm02SafeErrors;
import org.junit.Assert;
import org.junit.Test;

import java.util.Map;

/** CADM-02-US-033 — safe client error envelope. */
public class Cadm02SafeErrorsTest {

    @Test
    public void envelopeNamesActionOffersNextStepAndReference() {
        Map<String, Object> env = Cadm02SafeErrors.envelope(
                "CADM02_SERVICE_UNAVAILABLE",
                "User administration is temporarily unavailable. Try again shortly.",
                "GET",
                "/api/v1/cadm/02/overview",
                "req-abc-123");
        Assert.assertEquals("Open overview", env.get("action"));
        Assert.assertTrue(String.valueOf(env.get("nextStep")).toLowerCase().contains("try again"));
        Assert.assertEquals("req-abc-123", env.get("requestReference"));
        Assert.assertFalse(Cadm02SafeErrors.looksUnsafeForClient(String.valueOf(env.get("detail"))));
    }

    @Test
    public void scrubRemovesSecretsFromLogs() {
        String scrubbed = Cadm02SafeErrors.scrubForLog("Authorization: Bearer abc.def.ghi password=secret123");
        Assert.assertFalse(scrubbed.toLowerCase().contains("bearer abc"));
        Assert.assertFalse(scrubbed.toLowerCase().contains("secret123"));
        Assert.assertTrue(scrubbed.contains("[redacted]"));
    }

    @Test
    public void unsafeClientTextDetected() {
        Assert.assertTrue(Cadm02SafeErrors.looksUnsafeForClient("java.sql.SQLException: boom"));
        Assert.assertTrue(Cadm02SafeErrors.looksUnsafeForClient("HMAC signature mismatch"));
        Assert.assertFalse(Cadm02SafeErrors.looksUnsafeForClient(
                "User administration is temporarily unavailable. Try again shortly."));
    }
}
