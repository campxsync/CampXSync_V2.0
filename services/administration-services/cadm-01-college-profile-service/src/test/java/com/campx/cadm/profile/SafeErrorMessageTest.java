package com.campx.cadm.profile;

import com.campx.cadm.profile.controller.Cadm01Controller;
import org.junit.Test;

import java.lang.reflect.Method;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * CADM-01-US-030 — safe client error messages (no stack / internal auth detail).
 */
public class SafeErrorMessageTest {

    @Test
    public void clientMessagesArePlainAndActionNamed() throws Exception {
        Method m = Cadm01Controller.class.getDeclaredMethod("clientMessage", String.class);
        m.setAccessible(true);
        String scope = (String) m.invoke(null, "CADM01_SCOPE_DENIED");
        String forbidden = (String) m.invoke(null, "CADM01_FORBIDDEN");
        String service = (String) m.invoke(null, "CADM01_SERVICE_UNAVAILABLE");
        assertTrue(scope.toLowerCase().contains("college"));
        assertTrue(forbidden.toLowerCase().contains("not authorized"));
        assertTrue(service.toLowerCase().contains("unavailable"));
        assertFalse(scope.contains("Exception"));
        assertFalse(forbidden.contains("stack"));
        assertFalse(service.contains("SQLException"));
        assertFalse(scope.contains("jwt"));
        assertFalse(forbidden.contains("HMAC"));
    }
}
