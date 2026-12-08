package com.campx.academic.attendance;

import com.campx.academic.attendance.client.TimetableEntriesClient;
import com.campx.academic.attendance.exception.AttendanceForbiddenException;
import com.campx.academic.attendance.exception.DependencyUnavailableException;
import com.campx.academic.attendance.security.UserSecurityContext;
import com.sun.net.httpserver.HttpServer;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Verifies ACD-06 Attendance client calls CADM-09 /attendance-entries in one batched call,
 * forwards signed-in user identity, and fails closed on 403 or service outage (US-069..US-073).
 */
public class AttendanceTimetableClientTest {

    private static HttpServer mockCadm09;
    private static int port;
    private static final AtomicInteger callCount = new AtomicInteger(0);
    private static volatile int nextStatus = 200;
    private static volatile String lastUserId;
    private static volatile String lastCollegeId;

    private static final UUID ENTRY_1 = UUID.fromString("a0000000-0000-0000-0000-000000000071");
    private static final UUID ENTRY_2 = UUID.fromString("a0000000-0000-0000-0000-000000000072");

    @BeforeClass
    public static void startMock() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        mockCadm09 = HttpServer.create(new InetSocketAddress(0), 0);
        port = mockCadm09.getAddress().getPort();
        mockCadm09.createContext("/api/v1/academics/timetables/attendance-entries", exchange -> {
            callCount.incrementAndGet();
            lastUserId = exchange.getRequestHeaders().getFirst("X-User-Id");
            lastCollegeId = exchange.getRequestHeaders().getFirst("X-College-Id");
            int status = nextStatus;
            String body = status == 200
                    ? "{\"success\":true,\"data\":{\"entries\":[{\"id\":\"" + ENTRY_1 + "\"},{\"id\":\"" + ENTRY_2 + "\"}]}}"
                    : "{\"success\":false,\"error\":{\"code\":\"DENIED\"}}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        mockCadm09.start();
    }

    @AfterClass
    public static void stopMock() {
        if (mockCadm09 != null) mockCadm09.stop(0);
        System.clearProperty("campx.internal.auth.enabled");
    }

    @Test
    public void testBatchedFetchForwardsUserIdentityAndReturnsIds() {
        callCount.set(0);
        nextStatus = 200;
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID collegeId = UUID.randomUUID();
        UserSecurityContext ctx = new UserSecurityContext(userId, tenantId, collegeId, null, "FACULTY", false);

        TimetableEntriesClient client = new TimetableEntriesClient("http://127.0.0.1:" + port, 1000, 2000);
        List<UUID> ids = client.fetchEntryIdsBySubject(ctx, UUID.randomUUID(), null);

        assertEquals(1, callCount.get());
        assertEquals(userId.toString(), lastUserId);
        assertEquals(collegeId.toString(), lastCollegeId);
        assertEquals(2, ids.size());
        assertTrue(ids.contains(ENTRY_1));
        assertTrue(ids.contains(ENTRY_2));
    }

    @Test(expected = AttendanceForbiddenException.class)
    public void testForbiddenFromCadm09FailsClosed() {
        nextStatus = 403;
        UserSecurityContext ctx = new UserSecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "STUDENT", false);
        TimetableEntriesClient client = new TimetableEntriesClient("http://127.0.0.1:" + port, 1000, 2000);
        client.fetchEntryIdsBySubject(ctx, UUID.randomUUID(), null);
    }

    @Test(expected = DependencyUnavailableException.class)
    public void testUnavailableCadm09FailsClosedWith503() {
        UserSecurityContext ctx = new UserSecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "FACULTY", false);
        TimetableEntriesClient client = new TimetableEntriesClient("http://127.0.0.1:19999", 500, 500);
        client.fetchEntryIdsBySubject(ctx, UUID.randomUUID(), null);
    }
}
