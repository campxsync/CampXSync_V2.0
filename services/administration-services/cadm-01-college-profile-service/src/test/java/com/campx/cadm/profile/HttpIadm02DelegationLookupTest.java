package com.campx.cadm.profile;

import com.campx.cadm.profile.delegation.DelegationOutcome;
import com.campx.cadm.profile.delegation.DelegationResult;
import com.campx.cadm.profile.delegation.HttpIadm02DelegationLookup;
import com.sun.net.httpserver.HttpServer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * CADM-01-US-006 — HTTP adapter against a local fake IADM-02 responder.
 */
public class HttpIadm02DelegationLookupTest {

    private static final UUID TENANT = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final UUID COLLEGE = UUID.fromString("a0000000-0000-4000-8000-000000000002");

    private HttpServer server;
    private String baseUrl;
    private final AtomicReference<String> responseBody = new AtomicReference<String>("");
    private final AtomicReference<Integer> responseStatus = new AtomicReference<Integer>(Integer.valueOf(200));

    @Before
    public void start() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/iadm/02/consumer/delegation-lookup", exchange -> {
            byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus.get().intValue(), bytes.length);
            OutputStream os = exchange.getResponseBody();
            os.write(bytes);
            os.close();
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @After
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    public void mapsAllSixOutcomesAndUnknownRefuses() {
        HttpIadm02DelegationLookup client = new HttpIadm02DelegationLookup(baseUrl, null, 1000, 1000, null, null);

        responseBody.set("{\"outcome\":\"DELEGATED_VALID\",\"reason\":\"ok\",\"scope\":\"COLLEGE\"}");
        assertTrue(client.lookup(TENANT, COLLEGE, "website").permitsEdit());

        responseBody.set("{\"outcome\":\"NOT_DELEGATED\",\"reason\":\"none\"}");
        assertEquals(DelegationOutcome.NOT_DELEGATED, client.lookup(TENANT, COLLEGE, "email").getOutcome());

        responseBody.set("{\"outcome\":\"AMBIGUOUS\"}");
        assertEquals(DelegationOutcome.AMBIGUOUS, client.lookup(TENANT, COLLEGE, "website").getOutcome());

        responseBody.set("{\"outcome\":\"EXPIRED\"}");
        assertEquals(DelegationOutcome.EXPIRED, client.lookup(TENANT, COLLEGE, "website").getOutcome());

        responseBody.set("{\"outcome\":\"REVOKED\"}");
        assertEquals(DelegationOutcome.REVOKED, client.lookup(TENANT, COLLEGE, "website").getOutcome());

        responseBody.set("{\"outcome\":\"LOOKUP_UNAVAILABLE\"}");
        assertEquals(DelegationOutcome.LOOKUP_UNAVAILABLE, client.lookup(TENANT, COLLEGE, "website").getOutcome());

        responseBody.set("{\"outcome\":\"SOMETHING_ELSE\"}");
        assertEquals(DelegationOutcome.LOOKUP_UNAVAILABLE, client.lookup(TENANT, COLLEGE, "website").getOutcome());
        assertFalse(client.lookup(TENANT, COLLEGE, "website").permitsEdit());
    }

    @Test
    public void transportErrorIsUnavailable() {
        HttpIadm02DelegationLookup client = new HttpIadm02DelegationLookup(
                "http://127.0.0.1:1", null, 200, 200, null, null);
        DelegationResult r = client.lookup(TENANT, COLLEGE, "website");
        assertEquals(DelegationOutcome.LOOKUP_UNAVAILABLE, r.getOutcome());
        assertFalse(r.permitsEdit());
    }

    @Test
    public void httpNon200IsUnavailable() {
        responseStatus.set(Integer.valueOf(503));
        responseBody.set("{\"outcome\":\"DELEGATED_VALID\"}");
        HttpIadm02DelegationLookup client = new HttpIadm02DelegationLookup(baseUrl, null, 1000, 1000, null, null);
        assertEquals(DelegationOutcome.LOOKUP_UNAVAILABLE, client.lookup(TENANT, COLLEGE, "website").getOutcome());
    }

    @Test
    public void parseOutcomeHelper() {
        DelegationResult r = HttpIadm02DelegationLookup.parseOutcome("website",
                "{\"outcome\":\"DELEGATED_VALID\",\"reason\":\"Delegation is active and valid\",\"scope\":\"COLLEGE\"}");
        assertEquals(DelegationOutcome.DELEGATED_VALID, r.getOutcome());
        assertEquals("College-managed", r.settingStateLabel());
    }
}
