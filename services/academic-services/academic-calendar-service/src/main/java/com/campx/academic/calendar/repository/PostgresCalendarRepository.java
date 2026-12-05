package com.campx.academic.calendar.repository;

import com.campx.academic.calendar.config.DatabaseConnectionManager;
import com.campx.academic.calendar.exception.CalendarBadRequestException;
import com.campx.academic.calendar.exception.CalendarNotFoundException;
import com.campx.academic.calendar.exception.CalendarSecurityException;
import com.campx.academic.calendar.exception.CalendarValidationException;
import com.campx.academic.calendar.model.CalendarModels.*;
import com.campx.academic.calendar.security.CalendarResourceType;
import com.campx.academic.calendar.security.UserSecurityContext;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL persistence for {@code core.calendars}, {@code core.calendar_events},
 * {@code core.calendar_working_days}, and {@code acd.calendar_terms}.
 */
public class PostgresCalendarRepository implements CalendarRepository {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(PostgresCalendarRepository.class);
    private final DatabaseConnectionManager connectionManager;

    public PostgresCalendarRepository() {
        this(DatabaseConnectionManager.getInstance());
    }

    public PostgresCalendarRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public AcademicCalendar createCalendar(UserSecurityContext context, CreateCalendarRequest request,
                                           UUID collegeId, UUID academicYearId) {
        requireTenant(context);
        if (request == null || request.calendarCode == null || request.calendarCode.trim().isEmpty()) {
            throw new CalendarBadRequestException("calendarCode is mandatory");
        }
        if (request.name == null || request.name.trim().isEmpty()) {
            throw new CalendarBadRequestException("name is mandatory");
        }
        final UUID calendarId = UUID.randomUUID();
        final String code = request.calendarCode.trim().toUpperCase(Locale.ROOT);
        final String name = request.name.trim();

        return context.executeInTransaction(connectionManager, CalendarResourceType.CALENDAR, conn -> {
            context.requireAcD01Permission(conn, "acd01.write");

            String sql = "INSERT INTO core.calendars "
                    + "(id, tenant_id, college_id, academic_year_id, code, name, calendar_type, status, "
                    + "published_at, week_start_day, created_at, updated_at, created_by, updated_by, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, 'ACADEMIC', 'DRAFT', NULL, 1, now(), now(), ?, ?, 1) "
                    + "RETURNING id, tenant_id, college_id, academic_year_id, code, name, status, published_at, "
                    + "row_version, created_at, updated_at";

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, calendarId);
                ps.setObject(2, context.getTenantId());
                if (collegeId != null) ps.setObject(3, collegeId); else ps.setNull(3, Types.OTHER);
                if (academicYearId != null) ps.setObject(4, academicYearId); else ps.setNull(4, Types.OTHER);
                ps.setString(5, code);
                ps.setString(6, name);
                ps.setObject(7, context.getUserId());
                ps.setObject(8, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new RuntimeException("Calendar insert returned no row");
                    logger.info("Created calendar {} code={}", calendarId, code);
                    return mapCalendar(rs, request);
                }
            } catch (SQLException e) {
                if ("23505".equals(e.getSQLState())) {
                    throw new CalendarValidationException("Calendar code already exists: " + code);
                }
                throw e;
            }
        });
    }

    @Override
    public Optional<AcademicCalendar> findById(UserSecurityContext context, String calendarId) {
        UUID id = parseUuid(calendarId, "calendarId");
        return context.executeInTransaction(connectionManager, CalendarResourceType.CALENDAR, conn -> {
            context.requireAcD01Permission(conn, "acd01.view");
            String sql = "SELECT id, tenant_id, college_id, academic_year_id, code, name, status, published_at, "
                    + "row_version, created_at, updated_at FROM core.calendars "
                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, id);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.empty();
                    return Optional.of(mapCalendar(rs, null));
                }
            }
        });
    }

    @Override
    public List<AcademicCalendar> listCalendars(UserSecurityContext context, UUID collegeId, UUID academicYearId,
                                                CalendarStatus statusFilter, int limit) {
        int capped = limit <= 0 ? 50 : Math.min(limit, 200);
        return context.executeInTransaction(connectionManager, CalendarResourceType.CALENDAR, conn -> {
            context.requireAcD01Permission(conn, "acd01.view");
            StringBuilder sql = new StringBuilder(
                    "SELECT id, tenant_id, college_id, academic_year_id, code, name, status, published_at, "
                            + "row_version, created_at, updated_at FROM core.calendars "
                            + "WHERE tenant_id = ? AND deleted_at IS NULL ");
            if (collegeId != null) sql.append("AND college_id = ? ");
            if (academicYearId != null) sql.append("AND academic_year_id = ? ");
            if (statusFilter != null) sql.append("AND status = ? ");
            sql.append("ORDER BY updated_at DESC LIMIT ?");

            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int idx = 1;
                ps.setObject(idx++, context.getTenantId());
                if (collegeId != null) ps.setObject(idx++, collegeId);
                if (academicYearId != null) ps.setObject(idx++, academicYearId);
                if (statusFilter != null) ps.setString(idx++, toDbCalendarStatus(statusFilter.name()));
                ps.setInt(idx, capped);
                try (ResultSet rs = ps.executeQuery()) {
                    List<AcademicCalendar> list = new ArrayList<>();
                    while (rs.next()) list.add(mapCalendar(rs, null));
                    return list;
                }
            }
        });
    }

    @Override
    public AcademicCalendar updateCalendar(UserSecurityContext context, String calendarId,
                                           UpdateCalendarRequest request) {
        UUID id = parseUuid(calendarId, "calendarId");
        if (request == null) throw new CalendarBadRequestException("Update payload cannot be null");

        return context.executeInTransaction(connectionManager, CalendarResourceType.CALENDAR, conn -> {
            context.requireAcD01Permission(conn, "acd01.write");
            String sql = "UPDATE core.calendars SET "
                    + "name = COALESCE(?, name), updated_at = now(), updated_by = ?, row_version = row_version + 1 "
                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL AND status = 'DRAFT' "
                    + "RETURNING id, tenant_id, college_id, academic_year_id, code, name, status, published_at, "
                    + "row_version, created_at, updated_at";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, request.name != null ? request.name.trim() : null);
                ps.setObject(2, context.getUserId());
                ps.setObject(3, id);
                ps.setObject(4, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new CalendarNotFoundException("Academic calendar not found or not editable: " + calendarId);
                    return mapCalendar(rs, null);
                }
            }
        });
    }

    @Override
    public AcademicCalendar updateStatus(UserSecurityContext context, String calendarId, CalendarStatus domainStatus,
                                         boolean setPublishedTimestamp) {
        UUID id = parseUuid(calendarId, "calendarId");
        final String dbStatus = toDbCalendarStatus(domainStatus.name());
        final String permission = "PUBLISHED".equals(dbStatus) || "ARCHIVED".equals(dbStatus)
                ? "acd01.manage" : "acd01.write";

        return context.executeInTransaction(connectionManager, CalendarResourceType.CALENDAR, conn -> {
            context.requireAcD01Permission(conn, permission);
            String sql = "UPDATE core.calendars SET status = ?, "
                    + (setPublishedTimestamp ? "published_at = now(), " : "")
                    + "updated_at = now(), updated_by = ?, row_version = row_version + 1 "
                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL "
                    + "RETURNING id, tenant_id, college_id, academic_year_id, code, name, status, published_at, "
                    + "row_version, created_at, updated_at";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, dbStatus);
                ps.setObject(2, context.getUserId());
                ps.setObject(3, id);
                ps.setObject(4, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new CalendarNotFoundException("Academic calendar not found: " + calendarId);
                    return mapCalendar(rs, null);
                }
            }
        });
    }

    @Override
    public CalendarTerm createTerm(UserSecurityContext context, String calendarId, AddTermRequest request) {
        UUID calId = parseUuid(calendarId, "calendarId");
        if (request == null || request.name == null || request.name.trim().isEmpty()) {
            throw new CalendarBadRequestException("term name is required");
        }
        if (request.startDate == null || request.endDate == null) {
            throw new CalendarBadRequestException("term startDate and endDate are required");
        }
        LocalDate start = LocalDate.parse(request.startDate.trim());
        LocalDate end = LocalDate.parse(request.endDate.trim());
        if (!end.isAfter(start)) {
            throw new CalendarValidationException("term end_date must be after start_date");
        }
        short termNo = (short) Math.max(1, request.sequenceNo);
        String termCode = request.termCode != null ? request.termCode.trim().toUpperCase(Locale.ROOT) : ("T" + termNo);
        UUID termId = UUID.randomUUID();

        return context.executeInTransaction(connectionManager, CalendarResourceType.TERM, conn -> {
            context.requireAcD09Permission(conn, "acd09.write");
            ensureCalendarExists(conn, context, calId);

            String sql = "INSERT INTO acd.calendar_terms "
                    + "(id, tenant_id, calendar_id, term_no, name, term_type, start_date, end_date, status, "
                    + "created_at, updated_at, created_by, updated_by, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, 'SEMESTER', ?, ?, 'PLANNED', now(), now(), ?, ?, 1) "
                    + "RETURNING id, tenant_id, calendar_id, term_no, name, term_type, start_date, end_date, status, "
                    + "row_version, created_at, updated_at";

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, termId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, calId);
                ps.setShort(4, termNo);
                ps.setString(5, request.name.trim());
                ps.setDate(6, Date.valueOf(start));
                ps.setDate(7, Date.valueOf(end));
                ps.setObject(8, context.getUserId());
                ps.setObject(9, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new RuntimeException("Term insert returned no row");
                    return mapTerm(rs, calId.toString(), termCode);
                }
            }
        });
    }

    @Override
    public List<CalendarTerm> listTerms(UserSecurityContext context, String calendarId) {
        UUID calId = parseUuid(calendarId, "calendarId");
        return context.executeInTransaction(connectionManager, CalendarResourceType.TERM, conn -> {
            context.requireAcD09Permission(conn, "acd09.view");
            String sql = "SELECT id, tenant_id, calendar_id, term_no, name, term_type, start_date, end_date, status, "
                    + "row_version, created_at, updated_at FROM acd.calendar_terms "
                    + "WHERE calendar_id = ? AND tenant_id = ? AND deleted_at IS NULL ORDER BY term_no";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, calId);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    List<CalendarTerm> list = new ArrayList<>();
                    while (rs.next()) {
                        String code = "T" + rs.getShort("term_no");
                        list.add(mapTerm(rs, calendarId, code));
                    }
                    return list;
                }
            }
        });
    }

    @Override
    public CalendarEvent createEvent(UserSecurityContext context, String calendarId, AddEventRequest request) {
        UUID calId = parseUuid(calendarId, "calendarId");
        if (request == null || request.title == null || request.title.trim().isEmpty()) {
            throw new CalendarBadRequestException("event title is required");
        }
        if (request.startDate == null) {
            throw new CalendarBadRequestException("event startDate is required");
        }
        String endStr = request.endDate != null ? request.endDate.trim() : request.startDate.trim();
        LocalDate start = LocalDate.parse(request.startDate.trim());
        LocalDate end = LocalDate.parse(endStr);
        if (end.isBefore(start)) {
            throw new CalendarValidationException("event end_date must be >= start_date");
        }
        String dbEventType = toDbEventType(request.eventType);
        boolean isHoliday = "HOLIDAY".equals(dbEventType);
        UUID eventId = UUID.randomUUID();
        String eventCode = request.eventCode != null ? request.eventCode.trim().toUpperCase(Locale.ROOT)
                : ("EVT-" + eventId.toString().substring(0, 8).toUpperCase(Locale.ROOT));

        return context.executeInTransaction(connectionManager, CalendarResourceType.CALENDAR, conn -> {
            context.requireAcD01Permission(conn, "acd01.write");
            ensureCalendarExists(conn, context, calId);

            String sql = "INSERT INTO core.calendar_events "
                    + "(id, tenant_id, calendar_id, event_type, title, description, start_date, end_date, "
                    + "is_holiday, applies_to, created_at, updated_at, created_by, updated_by, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, '{}'::jsonb, now(), now(), ?, ?, 1) "
                    + "RETURNING id, tenant_id, calendar_id, event_type, title, description, start_date, end_date, "
                    + "is_holiday, row_version, created_at, updated_at";

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, eventId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, calId);
                ps.setString(4, dbEventType);
                ps.setString(5, request.title.trim());
                ps.setString(6, request.description);
                ps.setDate(7, Date.valueOf(start));
                ps.setDate(8, Date.valueOf(end));
                ps.setBoolean(9, isHoliday);
                ps.setObject(10, context.getUserId());
                ps.setObject(11, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new RuntimeException("Event insert returned no row");
                    return mapEvent(rs, calendarId, eventCode);
                }
            }
        });
    }

    @Override
    public List<CalendarEvent> listEvents(UserSecurityContext context, String calendarId) {
        UUID calId = parseUuid(calendarId, "calendarId");
        return context.executeInTransaction(connectionManager, CalendarResourceType.CALENDAR, conn -> {
            context.requireAcD01Permission(conn, "acd01.view");
            String sql = "SELECT id, tenant_id, calendar_id, event_type, title, description, start_date, end_date, "
                    + "is_holiday, row_version, created_at, updated_at FROM core.calendar_events "
                    + "WHERE calendar_id = ? AND tenant_id = ? AND deleted_at IS NULL ORDER BY start_date";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, calId);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    List<CalendarEvent> list = new ArrayList<>();
                    while (rs.next()) {
                        list.add(mapEvent(rs, calendarId, rs.getString("title")));
                    }
                    return list;
                }
            }
        });
    }

    @Override
    public void upsertWorkingDay(UserSecurityContext context, String calendarId, short dayOfWeek,
                                 boolean isWorking, boolean isHalfDay) {
        UUID calId = parseUuid(calendarId, "calendarId");
        if (dayOfWeek < 0 || dayOfWeek > 6) {
            throw new CalendarBadRequestException("dayOfWeek must be between 0 and 6");
        }
        context.executeInTransaction(connectionManager, CalendarResourceType.CALENDAR, conn -> {
            context.requireAcD01Permission(conn, "acd01.write");
            ensureCalendarExists(conn, context, calId);

            String sql = "INSERT INTO core.calendar_working_days "
                    + "(id, tenant_id, calendar_id, day_of_week, is_working, is_half_day, "
                    + "created_at, updated_at, created_by, updated_by, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, now(), now(), ?, ?, 1) "
                    + "ON CONFLICT (tenant_id, calendar_id, day_of_week) WHERE deleted_at IS NULL "
                    + "DO UPDATE SET is_working = EXCLUDED.is_working, is_half_day = EXCLUDED.is_half_day, "
                    + "updated_at = now(), updated_by = EXCLUDED.updated_by, "
                    + "row_version = core.calendar_working_days.row_version + 1";

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, UUID.randomUUID());
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, calId);
                ps.setShort(4, dayOfWeek);
                ps.setBoolean(5, isWorking);
                ps.setBoolean(6, isHalfDay);
                ps.setObject(7, context.getUserId());
                ps.setObject(8, context.getUserId());
                ps.executeUpdate();
            }
            return null;
        });
    }

    private void ensureCalendarExists(Connection conn, UserSecurityContext context, UUID calendarId)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM core.calendars WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, calendarId);
            ps.setObject(2, context.getTenantId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new CalendarNotFoundException("Academic calendar not found: " + calendarId);
            }
        }
    }

    private static void requireTenant(UserSecurityContext context) {
        if (context == null || context.getTenantId() == null) {
            throw CalendarSecurityException.unauthorized("Missing required security context: tenantId");
        }
    }

    static String toDbCalendarStatus(String domainStatus) {
        if (domainStatus == null) return "DRAFT";
        String s = domainStatus.trim().toUpperCase(Locale.ROOT);
        if ("PUBLISHED".equals(s)) return "PUBLISHED";
        if ("SUPERSEDED".equals(s) || "CANCELLED".equals(s)) return "ARCHIVED";
        return "DRAFT";
    }

    static CalendarStatus fromDbCalendarStatus(String dbStatus) {
        if (dbStatus == null) return CalendarStatus.DRAFT;
        String s = dbStatus.trim().toUpperCase(Locale.ROOT);
        if ("PUBLISHED".equals(s)) return CalendarStatus.PUBLISHED;
        if ("ARCHIVED".equals(s)) return CalendarStatus.CANCELLED;
        return CalendarStatus.DRAFT;
    }

    static TermStatus fromDbTermStatus(String dbStatus) {
        if (dbStatus == null) return TermStatus.ACTIVE;
        String s = dbStatus.trim().toUpperCase(Locale.ROOT);
        if ("CLOSED".equals(s) || "PLANNED".equals(s)) return TermStatus.INACTIVE;
        return TermStatus.ACTIVE;
    }

    static String toDbEventType(String domainType) {
        if (domainType == null) return "EVENT";
        String s = domainType.trim().toUpperCase(Locale.ROOT);
        if ("HOLIDAY".equals(s)) return "HOLIDAY";
        if ("EXAM".equals(s)) return "EXAM";
        if ("REGISTRATION".equals(s) || "ORIENTATION".equals(s) || "ACADEMIC".equals(s)) return "EVENT";
        if ("WORKING_DAY_OVERRIDE".equals(s)) return "OTHER";
        return "EVENT";
    }

    static EventType fromDbEventType(String dbType) {
        if (dbType == null) return EventType.ACADEMIC;
        String s = dbType.trim().toUpperCase(Locale.ROOT);
        if ("HOLIDAY".equals(s)) return EventType.HOLIDAY;
        if ("EXAM".equals(s)) return EventType.EXAM;
        return EventType.ACADEMIC;
    }

    private static AcademicCalendar mapCalendar(ResultSet rs, CreateCalendarRequest sourceRequest) throws SQLException {
        AcademicCalendar cal = new AcademicCalendar();
        cal.setId(rs.getString("id"));
        cal.setTenantId(rs.getString("tenant_id"));
        Object college = rs.getObject("college_id");
        if (college != null) cal.setInstitutionId(college.toString());
        Object ay = rs.getObject("academic_year_id");
        if (ay != null) cal.setAcademicYear(ay.toString());
        else if (sourceRequest != null && sourceRequest.academicYear != null) {
            cal.setAcademicYear(sourceRequest.academicYear);
        }
        cal.setCalendarCode(rs.getString("code"));
        cal.setName(rs.getString("name"));
        cal.setStatus(fromDbCalendarStatus(rs.getString("status")));
        cal.setCurrentVersion(rs.getInt("row_version"));
        Timestamp pub = rs.getTimestamp("published_at");
        if (pub != null) cal.setPublishedAt(pub.getTime());
        Timestamp cat = rs.getTimestamp("created_at");
        if (cat != null) cal.setCreatedAt(cat.getTime());
        Timestamp uat = rs.getTimestamp("updated_at");
        if (uat != null) cal.setUpdatedAt(uat.getTime());
        if (sourceRequest != null) {
            cal.setDescription(sourceRequest.description);
            cal.setTimezone(sourceRequest.timezone);
        }
        return cal;
    }

    private static CalendarTerm mapTerm(ResultSet rs, String calendarId, String termCode) throws SQLException {
        CalendarTerm term = new CalendarTerm();
        term.setId(rs.getString("id"));
        term.setTenantId(rs.getString("tenant_id"));
        term.setCalendarId(calendarId);
        term.setTermCode(termCode);
        term.setName(rs.getString("name"));
        term.setSequenceNo(rs.getShort("term_no"));
        Date sd = rs.getDate("start_date");
        Date ed = rs.getDate("end_date");
        if (sd != null) term.setStartDate(sd.toLocalDate().toString());
        if (ed != null) term.setEndDate(ed.toLocalDate().toString());
        term.setStatus(fromDbTermStatus(rs.getString("status")));
        term.setVersion(rs.getInt("row_version"));
        Timestamp cat = rs.getTimestamp("created_at");
        if (cat != null) term.setCreatedAt(cat.getTime());
        Timestamp uat = rs.getTimestamp("updated_at");
        if (uat != null) term.setUpdatedAt(uat.getTime());
        return term;
    }

    private static CalendarEvent mapEvent(ResultSet rs, String calendarId, String eventCode) throws SQLException {
        CalendarEvent event = new CalendarEvent();
        event.setId(rs.getString("id"));
        event.setTenantId(rs.getString("tenant_id"));
        event.setCalendarId(calendarId);
        event.setEventCode(eventCode);
        event.setEventType(fromDbEventType(rs.getString("event_type")));
        event.setTitle(rs.getString("title"));
        event.setDescription(rs.getString("description"));
        Date sd = rs.getDate("start_date");
        Date ed = rs.getDate("end_date");
        if (sd != null) event.setStartDate(sd.toLocalDate().toString());
        if (ed != null) event.setEndDate(ed.toLocalDate().toString());
        event.setAllDay(true);
        event.setVersion(rs.getInt("row_version"));
        Timestamp cat = rs.getTimestamp("created_at");
        if (cat != null) event.setCreatedAt(cat.getTime());
        Timestamp uat = rs.getTimestamp("updated_at");
        if (uat != null) event.setUpdatedAt(uat.getTime());
        return event;
    }

    private static UUID parseUuid(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new CalendarBadRequestException(field + " is required");
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new CalendarBadRequestException(field + " must be a UUID");
        }
    }

    public static UUID parseOptionalUuid(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}