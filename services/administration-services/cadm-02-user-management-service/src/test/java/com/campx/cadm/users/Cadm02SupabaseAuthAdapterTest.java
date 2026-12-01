package com.campx.cadm.users;

import com.campx.cadm.users.auth.Cadm02SupabaseAuthAdapter;
import org.junit.Assert;
import org.junit.Test;

import java.util.Map;

public class Cadm02SupabaseAuthAdapterTest {

    @Test
    public void capabilitiesAreHonest() {
        Cadm02SupabaseAuthAdapter adapter = new Cadm02SupabaseAuthAdapter("https://example.supabase.co", "sr-test-key", false);
        Map<String, Object> caps = adapter.capabilities();
        Assert.assertEquals("SUPPORTED", caps.get("invitation"));
        Assert.assertEquals("NOT_SUPPORTED", caps.get("resendInvitation"));
        Assert.assertEquals("SUPPORTED", caps.get("deactivate"));
        Assert.assertEquals("SUPPORTED", caps.get("reactivate"));
        Assert.assertEquals("NOT_SUPPORTED", caps.get("sessionRevocation"));
        Assert.assertEquals("CAPTURED", caps.get("devDeliveryMode"));
        Assert.assertEquals("server-env-only", caps.get("credentialLocation"));
        Assert.assertEquals("ban_duration", caps.get("deactivateMechanism"));
    }

    @Test
    public void captureModeInviteDoesNotRequireLiveCall() {
        Cadm02SupabaseAuthAdapter adapter = new Cadm02SupabaseAuthAdapter("https://example.supabase.co", "sr-secret-should-never-leak", false);
        Cadm02SupabaseAuthAdapter.AuthResult r = adapter.invite("user@example.test", "User", "idem-1");
        Assert.assertTrue(r.success);
        Assert.assertEquals("CADM02_AUTH_CAPTURED", r.code);
        Assert.assertEquals(Boolean.TRUE, r.data.get("notificationDeferred"));
        Cadm02SupabaseAuthAdapter.AuthResult created = adapter.createUser("user2@example.test", "User2", "idem-2");
        Assert.assertTrue(created.success);
        Assert.assertEquals("CADM02_AUTH_CAPTURED", created.code);
        Assert.assertEquals("adminCreate", created.data.get("path"));
    }

    @Test
    public void unsupportedOpsReturnExplicitUnsupported() {
        Cadm02SupabaseAuthAdapter adapter = new Cadm02SupabaseAuthAdapter("", "", false);
        Assert.assertTrue(adapter.resendInvitation("a@b.c", "i1").unsupported);
        Assert.assertTrue(adapter.revokeSessions("u1", "i4").unsupported);
        Assert.assertEquals("CADM02_AUTH_UNSUPPORTED", adapter.resendInvitation("a@b.c", "i5").code);
    }

    @Test
    public void captureModeDeactivateAndReactivateDoNotRequireLiveCall() {
        Cadm02SupabaseAuthAdapter adapter = new Cadm02SupabaseAuthAdapter(
                "https://example.supabase.co", "sr-secret-should-never-leak", false);
        Cadm02SupabaseAuthAdapter.AuthResult ban = adapter.deactivate("u1", "idem-ban");
        Assert.assertTrue(ban.success);
        Assert.assertFalse(ban.unsupported);
        Assert.assertEquals("CADM02_AUTH_DEACTIVATE_CAPTURED", ban.code);
        Assert.assertEquals("NOT_SUPPORTED", ban.data.get("sessionRevocation"));
        Cadm02SupabaseAuthAdapter.AuthResult unban = adapter.reactivate("u1", "idem-unban");
        Assert.assertTrue(unban.success);
        Assert.assertEquals("CADM02_AUTH_REACTIVATE_CAPTURED", unban.code);
    }

    @Test
    public void toStringAndMessagesNeverContainServiceRoleKey() {
        String secret = "sr-secret-should-never-leak-xyz";
        Cadm02SupabaseAuthAdapter adapter = new Cadm02SupabaseAuthAdapter("https://example.supabase.co", secret, false);
        Assert.assertFalse(adapter.toString().contains(secret));
        Cadm02SupabaseAuthAdapter.AuthResult r = adapter.invite("a@b.c", "n", "idem");
        Assert.assertFalse(r.detail.contains(secret));
        Assert.assertFalse(String.valueOf(r.data).contains(secret));
        Assert.assertFalse(adapter.capabilities().toString().contains(secret));
    }
}
