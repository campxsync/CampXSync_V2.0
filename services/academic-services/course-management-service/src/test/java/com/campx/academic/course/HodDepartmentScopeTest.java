package com.campx.academic.course;

import com.campx.academic.course.repository.InMemoryCourseRepository;
import com.campx.academic.course.security.UserSecurityContext;
import com.campx.academic.course.server.CourseServer;
import com.campx.academic.course.service.CourseDomainService;
import com.campx.logger.CampXLoggerFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit / HTTP tests for CADM-02 HOD department-scope contract on ACD-01.
 * Plain language: Head of Department (HOD / R08) asks which departments they head.
 */
public class HodDepartmentScopeTest {

    private static final int PORT = 18089;
    private CourseServer server;
    private InMemoryCourseRepository repo;

    private final UUID tenantId = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private final UUID collegeId = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private final UUID otherCollege = UUID.fromString("a0000000-0000-0000-0000-000000000099");
    private final UUID userId = UUID.fromString("c08a0000-0000-4000-8000-000000000008");
    private final UUID deptA = UUID.fromString("d08a0000-0000-4000-8000-000000000001");
    private final UUID deptB = UUID.fromString("d08a0000-0000-4000-8000-000000000002");

    @Before
    public void setUp() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        repo = new InMemoryCourseRepository();
        server = new CourseServer(PORT, new CourseDomainService(repo));
        server.start();
    }

    @After
    public void tearDown() {
        if (server != null) {
            server.stop();
        }
        System.clearProperty("campx.internal.auth.enabled");
        CampXLoggerFactory.flush();
    }

    @Test
    public void domainReturnsSeededDepartmentsIncludingTwo() {
        repo.seedHodDepartments(tenantId, collegeId, userId, Arrays.asList(deptA, deptB));
        UserSecurityContext ctx = new UserSecurityContext(userId, tenantId);
        List<UUID> ids = new CourseDomainService(repo).listHodDepartmentIds(ctx, collegeId);
        assertEquals(2, ids.size());
        assertTrue(ids.contains(deptA));
        assertTrue(ids.contains(deptB));
    }

    @Test
    public void domainReturnsEmptyWhenNoHead() {
        UserSecurityContext ctx = new UserSecurityContext(userId, tenantId);
        List<UUID> ids = new CourseDomainService(repo).listHodDepartmentIds(ctx, collegeId);
        assertTrue(ids.isEmpty());
    }

    @Test
    public void domainIgnoresOtherCollegeSeed() {
        repo.seedHodDepartments(tenantId, otherCollege, userId, Collections.singletonList(deptA));
        UserSecurityContext ctx = new UserSecurityContext(userId, tenantId);
        assertTrue(new CourseDomainService(repo).listHodDepartmentIds(ctx, collegeId).isEmpty());
    }

    @Test
    public void httpReturnsDepartmentIdsForHod() throws Exception {
        repo.seedHodDepartments(tenantId, collegeId, userId, Collections.singletonList(deptA));
        HttpURLConnection conn = openGet("HOD");
        assertEquals(200, conn.getResponseCode());
        String body = read(conn);
        assertTrue(body.contains(deptA.toString()));
        assertTrue(body.contains("\"departmentIds\":["));
        assertTrue(body.contains(userId.toString()));
    }

    @Test
    public void httpReturnsEmptyArrayWhenNoHead() throws Exception {
        HttpURLConnection conn = openGet("R08");
        assertEquals(200, conn.getResponseCode());
        String body = read(conn);
        assertTrue(body.contains("\"departmentIds\":[]"));
    }

    @Test
    public void httpDeniesStudentCaller() throws Exception {
        HttpURLConnection conn = openGet("STUDENT");
        assertEquals(403, conn.getResponseCode());
        String body = readError(conn);
        assertTrue(body.toLowerCase().contains("forbidden") || body.contains("ACD01_HOD_SCOPE_CALLER_DENIED"));
        assertFalse(body.contains(deptA.toString()));
    }

    @Test
    public void httpRequiresCollegeHeader() throws Exception {
        URL url = new URL("http://127.0.0.1:" + PORT + "/api/v1/courses/hod-department-scope");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("X-User-Id", userId.toString());
        conn.setRequestProperty("X-Tenant-Id", tenantId.toString());
        conn.setRequestProperty("X-User-Role", "HOD");
        assertEquals(401, conn.getResponseCode());
    }

    private HttpURLConnection openGet(String role) throws Exception {
        URL url = new URL("http://127.0.0.1:" + PORT + "/api/v1/courses/hod-department-scope");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("X-User-Id", userId.toString());
        conn.setRequestProperty("X-Tenant-Id", tenantId.toString());
        conn.setRequestProperty("X-College-Id", collegeId.toString());
        conn.setRequestProperty("X-User-Role", role);
        return conn;
    }

    private static String read(HttpURLConnection conn) throws Exception {
        return readStream(conn.getInputStream());
    }

    private static String readError(HttpURLConnection conn) throws Exception {
        InputStream err = conn.getErrorStream();
        return err == null ? "" : readStream(err);
    }

    private static String readStream(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
