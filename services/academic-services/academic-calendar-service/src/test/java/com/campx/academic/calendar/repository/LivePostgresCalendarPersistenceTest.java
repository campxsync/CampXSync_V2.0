package com.campx.academic.calendar.repository;

import com.campx.academic.calendar.config.DatabaseConnectionManager;
import com.campx.academic.calendar.exception.CalendarSecurityException;
import com.campx.academic.calendar.model.CalendarModels.AddEventRequest;
import com.campx.academic.calendar.model.CalendarModels.AddTermRequest;
import com.campx.academic.calendar.model.CalendarModels.AcademicCalendar;
import com.campx.academic.calendar.model.CalendarModels.CalendarEvent;
import com.campx.academic.calendar.model.CalendarModels.CalendarTerm;
import com.campx.academic.calendar.model.CalendarModels.CreateCalendarRequest;
import com.campx.academic.calendar.security.UserSecurityContext;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Live PostgreSQL read-back for calendar tables on DEV. */
public class LivePostgresCalendarPersistenceTest {

    private DatabaseConnectionManager connectionManager;
    private PostgresCalendarRepository repository;
    private UserSecurityContext academicAdminContext;
    private UUID tenantId;
    private UUID collegeId;
    private UUID academicYearId;
    private final List<UUID> createdCalendarIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();
    private final List<UUID> createdRoleAssignmentIds = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        assumeTrue(System.getenv("CAMPX_TEST_ENV") != null);
        assumeTrue(System.getenv("CAMPX_TEST_TENANT_ID") != null);
        assumeTrue(System.getenv("SUPABASE_JDBC_URL") != null);
        String jdbc = System.getenv("SUPABASE_JDBC_URL");
        String user = System.getenv("SUPABASE_USER");
        if (user == null) user = System.getenv("CAMPX_DB_USER");
        String identity = (jdbc != null ? jdbc : "") + " " + (user != null ? user : "");
        assumeTrue(identity.contains("azulbaxszsqxymqmlwfe"));
        assumeTrue(!identity.contains("ekspahbsbwdpraaqfqui"));
        assumeTrue(!identity.contains("kpwdvvcschankgggitnj"));

        tenantId = UUID.fromString(System.getenv("CAMPX_TEST_TENANT_ID").trim());
        connectionManager = DatabaseConnectionManager.getInstance();
        repository = new PostgresCalendarRepository(connectionManager);

        try (Connection conn = connectionManager.getConnection()) {
            collegeId = resolveCollegeId(conn);
            academicYearId = resolveAcademicYearId(conn);
            UUID uid = UUID.randomUUID();
            provisionAcademicAdmin(conn, uid);
            academicAdminContext = new UserSecurityContext(uid, tenantId, false, "ACADEMIC_ADMIN");
        }
    }

    @After
    public void tearDown() {
        if (connectionManager == null) return;
        try (Connection conn = connectionManager.getConnection()) {
            for (UUID calId : createdCalendarIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM core.calendar_events WHERE calendar_id = ?")) {
                    ps.setObject(1, calId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.calendar_terms WHERE calendar_id = ?")) {
                    ps.setObject(1, calId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM core.calendars WHERE id = ?")) {
                    ps.setObject(1, calId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
            for (UUID raId : createdRoleAssignmentIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM iam.role_assignments WHERE id = ?")) {
                    ps.setObject(1, raId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
            for (UUID uid : createdUserIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM iam.user_profiles WHERE id = ?")) {
                    ps.setObject(1, uid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM auth.users WHERE id = ?")) {
                    ps.setObject(1, uid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    @Test
    public void createCalendarTermAndEventWithReadBack() {
        CreateCalendarRequest req = new CreateCalendarRequest();
        req.calendarCode = "WAVC-CAL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        req.name = "Wave C Live Calendar";
        req.academicYear = "2026-2027";

        AcademicCalendar created = repository.createCalendar(academicAdminContext, req, collegeId, academicYearId);
        assertNotNull(created.getId());
        createdCalendarIds.add(UUID.fromString(created.getId()));

        Optional<AcademicCalendar> found = repository.findById(academicAdminContext, created.getId());
        assertTrue(found.isPresent());

        AddTermRequest termReq = new AddTermRequest();
        termReq.termCode = "S1";
        termReq.name = "Semester 1";
        termReq.sequenceNo = 1;
        termReq.startDate = "2026-08-01";
        termReq.endDate = "2026-12-15";
        CalendarTerm term = repository.createTerm(academicAdminContext, created.getId(), termReq);
        assertNotNull(term.getId());

        AddEventRequest eventReq = new AddEventRequest();
        eventReq.eventCode = "HOL-01";
        eventReq.eventType = "HOLIDAY";
        eventReq.title = "Independence Day";
        eventReq.startDate = "2026-08-15";
        eventReq.endDate = "2026-08-15";
        CalendarEvent event = repository.createEvent(academicAdminContext, created.getId(), eventReq);
        assertNotNull(event.getId());

        assertFalse(repository.listTerms(academicAdminContext, created.getId()).isEmpty());
        assertFalse(repository.listEvents(academicAdminContext, created.getId()).isEmpty());
    }

    @Test
    public void missingIdentityFailsClosed() {
        UserSecurityContext noAuth = new UserSecurityContext(
                UUID.randomUUID(),
                UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff"),
                false,
                "ACADEMIC_ADMIN");
        try {
            repository.findById(noAuth, UUID.randomUUID().toString());
            fail("Expected security failure for cross-tenant identity");
        } catch (CalendarSecurityException e) {
            assertEquals(403, e.getStatusCode());
        } catch (RuntimeException e) {
            assertTrue(e.getMessage().contains("permission") || e.getCause() != null);
        }
    }

    private UUID resolveCollegeId(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY created_at ASC LIMIT 1")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return (UUID) rs.getObject("id");
            }
        }
        throw new IllegalStateException("No college");
    }

    private UUID resolveAcademicYearId(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM core.academic_years WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY created_at ASC LIMIT 1")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return (UUID) rs.getObject("id");
            }
        }
        return null;
    }

    private void provisionAcademicAdmin(Connection conn, UUID userId) throws SQLException {
        createdUserIds.add(userId);
        UUID raId = UUID.randomUUID();
        createdRoleAssignmentIds.add(raId);
        try (PreparedStatement userPs = conn.prepareStatement(
                "INSERT INTO auth.users (id, email) VALUES (?, ?) ON CONFLICT (id) DO NOTHING")) {
            userPs.setObject(1, userId);
            userPs.setString(2, "cal_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            userPs.executeUpdate();
        }
        UUID roleId;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM iam.roles WHERE code = 'ACADEMIC_ADMIN' LIMIT 1")) {
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new IllegalStateException("role missing");
                roleId = (UUID) rs.getObject("id");
            }
        }
        try (PreparedStatement profPs = conn.prepareStatement(
                "INSERT INTO iam.user_profiles (id, tenant_id, college_id, department_id, email, full_name, status, "
                        + "created_at, updated_at, row_version) "
                        + "VALUES (?, ?, ?, NULL, ?, ?, 'ACTIVE', now(), now(), 1) ON CONFLICT (id) DO NOTHING")) {
            profPs.setObject(1, userId);
            profPs.setObject(2, tenantId);
            profPs.setObject(3, collegeId);
            profPs.setString(4, "cal_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            profPs.setString(5, "Calendar Academic Admin");
            profPs.executeUpdate();
        }
        try (PreparedStatement raPs = conn.prepareStatement(
                "INSERT INTO iam.role_assignments (id, tenant_id, user_id, role_id, college_id, department_id, "
                        + "created_at, updated_at, row_version) VALUES (?, ?, ?, ?, ?, NULL, now(), now(), 1)")) {
            raPs.setObject(1, raId);
            raPs.setObject(2, tenantId);
            raPs.setObject(3, userId);
            raPs.setObject(4, roleId);
            raPs.setObject(5, collegeId);
            raPs.executeUpdate();
        }
    }
}