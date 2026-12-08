package com.campx.academic.timetable.repository;

import com.campx.academic.timetable.config.DatabaseConnectionManager;
import com.campx.academic.timetable.exception.*;
import com.campx.academic.timetable.security.UserSecurityContext;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/**
 * PostgreSQL persistence operations for CADM-09 Timetable Management (S0-S3):
 * period/slot templates, context selector, drafts with optimistic concurrency,
 * atomic all-or-nothing bulk-add, durable idempotency, 5-state validation,
 * publish/supersede/clone, and shared audit.events without row payloads.
 */
public class PostgresCadm09Operations {

    public static final int DEFAULT_MAX_BULK_ROWS = 100;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final DatabaseConnectionManager connectionManager;
    private final String calendarServiceBaseUrl;

    public PostgresCadm09Operations(DatabaseConnectionManager connectionManager) {
        this(connectionManager, System.getenv("ACD07_CALENDAR_URL") != null
                ? System.getenv("ACD07_CALENDAR_URL")
                : "http://127.0.0.1:8089");
    }

    public PostgresCadm09Operations(DatabaseConnectionManager connectionManager, String calendarServiceBaseUrl) {
        this.connectionManager = connectionManager;
        this.calendarServiceBaseUrl = calendarServiceBaseUrl;
    }

    // -------------------------------------------------------------------------
    // 1. Period & Slot Templates (US-017, US-018)
    // -------------------------------------------------------------------------

    public List<Map<String, Object>> listPeriodTemplates(UserSecurityContext ctx) {
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleView(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);
            List<Map<String, Object>> templates = new ArrayList<>();
            Map<UUID, List<Map<String, Object>>> slotsByTemplate = new HashMap<>();

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, template_id, slot_code, label, slot_order, start_time, end_time, row_version " +
                    "FROM acd.timetable_period_slots " +
                    "WHERE tenant_id = ? AND college_id = ? AND deleted_at IS NULL " +
                    "ORDER BY slot_order, start_time")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID tid = (UUID) rs.getObject("template_id");
                        Map<String, Object> slot = new LinkedHashMap<>();
                        slot.put("id", rs.getObject("id").toString());
                        slot.put("slotCode", rs.getString("slot_code"));
                        slot.put("label", rs.getString("label"));
                        slot.put("slotOrder", rs.getInt("slot_order"));
                        slot.put("startTime", rs.getTime("start_time").toLocalTime().toString());
                        slot.put("endTime", rs.getTime("end_time").toLocalTime().toString());
                        slot.put("rowVersion", rs.getInt("row_version"));
                        slotsByTemplate.computeIfAbsent(tid, k -> new ArrayList<>()).add(slot);
                    }
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, name, template_version, is_active, row_version, created_at, updated_at " +
                    "FROM acd.timetable_period_templates " +
                    "WHERE tenant_id = ? AND college_id = ? AND deleted_at IS NULL " +
                    "ORDER BY created_at DESC")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID id = (UUID) rs.getObject("id");
                        Map<String, Object> tpl = new LinkedHashMap<>();
                        tpl.put("id", id.toString());
                        tpl.put("name", rs.getString("name"));
                        tpl.put("templateVersion", rs.getInt("template_version"));
                        tpl.put("isActive", rs.getBoolean("is_active"));
                        tpl.put("rowVersion", rs.getInt("row_version"));
                        tpl.put("slots", slotsByTemplate.getOrDefault(id, Collections.emptyList()));
                        templates.add(tpl);
                    }
                }
            }
            return templates;
        });
    }

    public Map<String, Object> createPeriodTemplate(UserSecurityContext ctx, String name, List<Map<String, Object>> slots) {
        if (name == null || name.trim().isEmpty()) {
            throw new TimetableValidationException("Period template name is required");
        }
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleWrite(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);
            UUID templateId = UUID.randomUUID();

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO acd.timetable_period_templates " +
                    "(id, tenant_id, college_id, name, template_version, is_active, created_by, updated_by, row_version) " +
                    "VALUES (?, ?, ?, ?, 1, true, ?, ?, 1)")) {
                ps.setObject(1, templateId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                ps.setString(4, name.trim());
                ps.setObject(5, ctx.getUserId());
                ps.setObject(6, ctx.getUserId());
                ps.executeUpdate();
            }

            List<Map<String, Object>> savedSlots = insertTemplateSlots(conn, ctx, collegeId, templateId, slots);
            writeAuditEvent(conn, ctx, collegeId, "TIMETABLE_PERIOD_TEMPLATE_CREATED", templateId);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", templateId.toString());
            res.put("name", name.trim());
            res.put("templateVersion", 1);
            res.put("isActive", true);
            res.put("rowVersion", 1);
            res.put("slots", savedSlots);
            return res;
        });
    }

    public Map<String, Object> updatePeriodTemplate(UserSecurityContext ctx, UUID templateId, String name,
                                                    List<Map<String, Object>> slots, int expectedRowVersion) {
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleWrite(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            int updated;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.timetable_period_templates " +
                    "SET name = COALESCE(?, name), template_version = template_version + 1, " +
                    "row_version = row_version + 1, updated_at = now(), updated_by = ? " +
                    "WHERE id = ? AND tenant_id = ? AND college_id = ? AND row_version = ? AND deleted_at IS NULL")) {
                ps.setString(1, name != null && !name.trim().isEmpty() ? name.trim() : null);
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, templateId);
                ps.setObject(4, ctx.getTenantId());
                ps.setObject(5, collegeId);
                ps.setInt(6, expectedRowVersion);
                updated = ps.executeUpdate();
            }
            if (updated == 0) {
                throw new TimetableStaleVersionException("Period template not found or modified concurrently");
            }

            // Soft-delete existing slots of this template; published timetable entries keep their own start_time/end_time!
            if (slots != null) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE acd.timetable_period_slots SET deleted_at = now(), updated_by = ? " +
                        "WHERE template_id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setObject(2, templateId);
                    ps.setObject(3, ctx.getTenantId());
                    ps.setObject(4, collegeId);
                    ps.executeUpdate();
                }
                insertTemplateSlots(conn, ctx, collegeId, templateId, slots);
            }

            writeAuditEvent(conn, ctx, collegeId, "TIMETABLE_PERIOD_TEMPLATE_UPDATED", templateId);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", templateId.toString());
            res.put("updated", true);
            return res;
        });
    }

    private List<Map<String, Object>> insertTemplateSlots(Connection conn, UserSecurityContext ctx, UUID collegeId,
                                                            UUID templateId, List<Map<String, Object>> slots) throws SQLException {
        List<Map<String, Object>> saved = new ArrayList<>();
        if (slots == null || slots.isEmpty()) {
            return saved;
        }
        int order = 1;
        for (Map<String, Object> s : slots) {
            String slotCode = s.get("slotCode") != null ? String.valueOf(s.get("slotCode")).trim() : "P" + order;
            String label = s.get("label") != null ? String.valueOf(s.get("label")).trim() : slotCode;
            int slotOrder = s.get("slotOrder") instanceof Number ? ((Number) s.get("slotOrder")).intValue() : order;
            LocalTime start = LocalTime.parse(String.valueOf(s.get("startTime")).trim());
            LocalTime end = LocalTime.parse(String.valueOf(s.get("endTime")).trim());
            if (!end.isAfter(start)) {
                throw new TimetableValidationException("Slot endTime must be after startTime for " + slotCode);
            }
            UUID slotId = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO acd.timetable_period_slots " +
                    "(id, tenant_id, college_id, template_id, slot_code, label, slot_order, start_time, end_time, created_by, updated_by, row_version) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)")) {
                ps.setObject(1, slotId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                ps.setObject(4, templateId);
                ps.setString(5, slotCode);
                ps.setString(6, label);
                ps.setShort(7, (short) slotOrder);
                ps.setTime(8, Time.valueOf(start));
                ps.setTime(9, Time.valueOf(end));
                ps.setObject(10, ctx.getUserId());
                ps.setObject(11, ctx.getUserId());
                ps.executeUpdate();
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", slotId.toString());
            row.put("slotCode", slotCode);
            row.put("label", label);
            row.put("slotOrder", slotOrder);
            row.put("startTime", start.toString());
            row.put("endTime", end.toString());
            saved.add(row);
            order++;
        }
        return saved;
    }

    // -------------------------------------------------------------------------
    // 2. Context Selector & Timetable List (US-020, US-021)
    // -------------------------------------------------------------------------

    public Map<String, Object> listAuthorizedContexts(UserSecurityContext ctx) {
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleView(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            List<Map<String, Object>> terms = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, term_no, name, start_date, end_date, status FROM acd.calendar_terms " +
                    "WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY start_date DESC")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getObject("id").toString());
                        m.put("termNo", rs.getObject("term_no"));
                        m.put("name", rs.getString("name"));
                        m.put("startDate", rs.getDate("start_date") != null ? rs.getDate("start_date").toString() : null);
                        m.put("endDate", rs.getDate("end_date") != null ? rs.getDate("end_date").toString() : null);
                        m.put("status", rs.getString("status"));
                        terms.add(m);
                    }
                }
            }

            List<Map<String, Object>> batches = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, code, name, program_id, status FROM acd.batches " +
                    "WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY name")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getObject("id").toString());
                        m.put("code", rs.getString("code"));
                        m.put("name", rs.getString("name"));
                        m.put("programId", rs.getObject("program_id") != null ? rs.getObject("program_id").toString() : null);
                        m.put("status", rs.getString("status"));
                        batches.add(m);
                    }
                }
            }

            List<Map<String, Object>> timetables = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT t.id, t.name, t.term_id, t.batch_id, t.status, t.row_version, " +
                    "  (SELECT tv.id FROM acd.timetable_versions tv WHERE tv.timetable_id = t.id AND tv.deleted_at IS NULL " +
                    "   ORDER BY CASE WHEN tv.status = 'DRAFT' THEN 0 WHEN tv.status = 'VALIDATED' THEN 1 WHEN tv.status = 'PUBLISHED' THEN 2 ELSE 3 END, tv.version_no DESC LIMIT 1) AS active_version_id, " +
                    "  (SELECT tv.version_no FROM acd.timetable_versions tv WHERE tv.timetable_id = t.id AND tv.deleted_at IS NULL " +
                    "   ORDER BY CASE WHEN tv.status = 'DRAFT' THEN 0 WHEN tv.status = 'VALIDATED' THEN 1 WHEN tv.status = 'PUBLISHED' THEN 2 ELSE 3 END, tv.version_no DESC LIMIT 1) AS active_version_no, " +
                    "  (SELECT tv.status FROM acd.timetable_versions tv WHERE tv.timetable_id = t.id AND tv.deleted_at IS NULL " +
                    "   ORDER BY CASE WHEN tv.status = 'DRAFT' THEN 0 WHEN tv.status = 'VALIDATED' THEN 1 WHEN tv.status = 'PUBLISHED' THEN 2 ELSE 3 END, tv.version_no DESC LIMIT 1) AS active_version_status, " +
                    "  (SELECT tv.row_version FROM acd.timetable_versions tv WHERE tv.timetable_id = t.id AND tv.deleted_at IS NULL " +
                    "   ORDER BY CASE WHEN tv.status = 'DRAFT' THEN 0 WHEN tv.status = 'VALIDATED' THEN 1 WHEN tv.status = 'PUBLISHED' THEN 2 ELSE 3 END, tv.version_no DESC LIMIT 1) AS active_version_row_version " +
                    "FROM acd.timetables t " +
                    "WHERE t.tenant_id = ? AND t.college_id = ? AND t.deleted_at IS NULL " +
                    "ORDER BY t.created_at DESC")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getObject("id").toString());
                        m.put("name", rs.getString("name"));
                        m.put("termId", rs.getObject("term_id").toString());
                        m.put("batchId", rs.getObject("batch_id") != null ? rs.getObject("batch_id").toString() : null);
                        m.put("status", rs.getString("status"));
                        m.put("rowVersion", rs.getInt("row_version"));
                        m.put("activeVersionId", rs.getObject("active_version_id") != null ? rs.getObject("active_version_id").toString() : null);
                        m.put("activeVersionNo", rs.getObject("active_version_no"));
                        m.put("activeVersionStatus", rs.getString("active_version_status"));
                        m.put("activeVersionRowVersion", rs.getObject("active_version_row_version"));
                        timetables.add(m);
                    }
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("collegeId", collegeId.toString());
            result.put("terms", terms);
            result.put("batches", batches);
            result.put("timetables", timetables);
            return result;
        });
    }

    // -------------------------------------------------------------------------
    // 3. Drafts, Versions, Optimistic Concurrency & Idempotency (US-026..030)
    // -------------------------------------------------------------------------

    public Map<String, Object> createDraft(UserSecurityContext ctx, UUID termId, UUID batchId, String name,
                                           UUID periodTemplateId, String idempotencyKey, String requestHash) {
        if (termId == null || name == null || name.trim().isEmpty()) {
            throw new TimetableValidationException("termId and name are required to create a draft");
        }
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleWrite(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            Map<String, Object> replay = checkIdempotency(conn, ctx.getTenantId(), collegeId, "POST:/timetables", idempotencyKey, requestHash);
            if (replay != null) {
                return replay;
            }

            UUID timetableId = UUID.randomUUID();
            UUID versionId = UUID.randomUUID();

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO acd.timetables (id, tenant_id, college_id, term_id, batch_id, name, status, created_by, updated_by, row_version) " +
                    "VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, 1)")) {
                ps.setObject(1, timetableId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                ps.setObject(4, termId);
                ps.setObject(5, batchId);
                ps.setString(6, name.trim());
                ps.setObject(7, ctx.getUserId());
                ps.setObject(8, ctx.getUserId());
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO acd.timetable_versions " +
                    "(id, tenant_id, college_id, timetable_id, version_no, status, period_template_id, change_note, created_by, updated_by, row_version) " +
                    "VALUES (?, ?, ?, ?, 1, 'DRAFT', ?, 'Initial draft', ?, ?, 1)")) {
                ps.setObject(1, versionId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                ps.setObject(4, timetableId);
                ps.setObject(5, periodTemplateId);
                ps.setObject(6, ctx.getUserId());
                ps.setObject(7, ctx.getUserId());
                ps.executeUpdate();
            }

            writeAuditEvent(conn, ctx, collegeId, "TIMETABLE_DRAFT_CREATED", timetableId);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("timetableId", timetableId.toString());
            res.put("timetableVersionId", versionId.toString());
            res.put("versionNo", 1);
            res.put("status", "DRAFT");
            res.put("rowVersion", 1);
            res.put("name", name.trim());
            res.put("termId", termId.toString());
            res.put("batchId", batchId != null ? batchId.toString() : null);

            saveIdempotency(conn, ctx.getTenantId(), collegeId, "POST", "POST:/timetables", idempotencyKey, requestHash, 201, res, ctx.getUserId());
            return res;
        });
    }

    public Map<String, Object> deleteDraft(UserSecurityContext ctx, UUID timetableId, Integer expectedRowVersion) {
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleWrite(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            String status = null;
            int rowVersion = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT status, row_version FROM acd.timetables " +
                    "WHERE id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, timetableId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new TimetableNotFoundException("Timetable not found: " + timetableId);
                    }
                    status = rs.getString("status");
                    rowVersion = rs.getInt("row_version");
                }
            }
            if (!"DRAFT".equalsIgnoreCase(status)) {
                throw new TimetableImmutableException("Published or superseded timetables cannot be deleted (status=" + status + ")");
            }
            if (expectedRowVersion != null && expectedRowVersion != rowVersion) {
                throw new TimetableStaleVersionException("Stale timetable row_version: expected " + expectedRowVersion + ", actual " + rowVersion);
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.timetable_versions SET deleted_at = now(), updated_by = ? " +
                    "WHERE timetable_id = ? AND tenant_id = ? AND college_id = ? AND status = 'DRAFT' AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, timetableId);
                ps.setObject(3, ctx.getTenantId());
                ps.setObject(4, collegeId);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.timetables SET deleted_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE id = ? AND tenant_id = ? AND college_id = ? AND status = 'DRAFT' AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, timetableId);
                ps.setObject(3, ctx.getTenantId());
                ps.setObject(4, collegeId);
                ps.executeUpdate();
            }

            writeAuditEvent(conn, ctx, collegeId, "TIMETABLE_DRAFT_DELETED", timetableId);
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("deleted", true);
            res.put("timetableId", timetableId.toString());
            return res;
        });
    }

    public List<Map<String, Object>> getVersionHistory(UserSecurityContext ctx, UUID timetableId) {
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleView(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);
            List<Map<String, Object>> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, version_no, status, published_at, published_by, superseded_at, superseded_by_version_id, " +
                    "change_note, row_version, validation_summary, created_at " +
                    "FROM acd.timetable_versions " +
                    "WHERE timetable_id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL " +
                    "ORDER BY version_no DESC")) {
                ps.setObject(1, timetableId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> v = new LinkedHashMap<>();
                        v.put("id", rs.getObject("id").toString());
                        v.put("versionNo", rs.getInt("version_no"));
                        v.put("status", rs.getString("status"));
                        v.put("publishedAt", rs.getTimestamp("published_at") != null ? rs.getTimestamp("published_at").toInstant().toString() : null);
                        v.put("supersededAt", rs.getTimestamp("superseded_at") != null ? rs.getTimestamp("superseded_at").toInstant().toString() : null);
                        v.put("changeNote", rs.getString("change_note"));
                        v.put("rowVersion", rs.getInt("row_version"));
                        v.put("validationSummary", rs.getString("validation_summary"));
                        list.add(v);
                    }
                }
            }
            return list;
        });
    }

    // -------------------------------------------------------------------------
    // 4. Atomic All-or-Nothing Bulk-Add (US-032, US-033)
    // -------------------------------------------------------------------------

    public Map<String, Object> bulkAddEntries(UserSecurityContext ctx, UUID versionId, Integer expectedVersionRowVersion,
                                              List<Map<String, Object>> entries, String idempotencyKey, String requestHash) {
        if (entries == null || entries.isEmpty()) {
            throw new TimetableValidationException("Bulk entries list must not be empty");
        }
        if (entries.size() > DEFAULT_MAX_BULK_ROWS) {
            throw new TimetableValidationException("Bulk request exceeds measured row limit of " + DEFAULT_MAX_BULK_ROWS);
        }

        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleWrite(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            Map<String, Object> replay = checkIdempotency(conn, ctx.getTenantId(), collegeId,
                    "POST:/versions/" + versionId + "/entries/bulk", idempotencyKey, requestHash);
            if (replay != null) {
                return replay;
            }

            String vStatus = null;
            int vRowVersion = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT status, row_version FROM acd.timetable_versions " +
                    "WHERE id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL FOR UPDATE")) {
                ps.setObject(1, versionId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new TimetableNotFoundException("Timetable version not found: " + versionId);
                    }
                    vStatus = rs.getString("status");
                    vRowVersion = rs.getInt("row_version");
                }
            }

            if ("PUBLISHED".equalsIgnoreCase(vStatus) || "SUPERSEDED".equalsIgnoreCase(vStatus)) {
                throw new TimetableImmutableException("Cannot modify entries of a " + vStatus + " timetable version");
            }
            if (expectedVersionRowVersion != null && expectedVersionRowVersion != vRowVersion) {
                throw new TimetableStaleVersionException("Stale version row_version: expected " + expectedVersionRowVersion + ", actual " + vRowVersion);
            }

            // Preload valid section IDs, subject IDs, and period slots in 3 bounded queries (no per-row cross-service calls!)
            Set<UUID> validSections = loadValidIds(conn, "SELECT id FROM acd.course_sections WHERE tenant_id = ? AND deleted_at IS NULL", ctx.getTenantId());
            Set<UUID> validSubjects = loadValidIds(conn, "SELECT id FROM acd.subjects WHERE tenant_id = ? AND deleted_at IS NULL", ctx.getTenantId());
            Map<UUID, LocalTime[]> validPeriodSlots = loadPeriodSlots(conn, ctx.getTenantId(), collegeId);

            List<Map<String, Object>> errors = new ArrayList<>();
            List<PreparedRow> prepared = new ArrayList<>();

            for (int i = 0; i < entries.size(); i++) {
                Map<String, Object> item = entries.get(i);
                UUID sectionId = parseUuid(item.get("sectionId"));
                UUID subjectId = parseUuid(item.get("subjectId"));
                UUID periodSlotId = parseUuid(item.get("periodSlotId"));
                Integer dayOfWeek = item.get("dayOfWeek") instanceof Number ? ((Number) item.get("dayOfWeek")).intValue() : null;
                String entryType = item.get("entryType") != null ? String.valueOf(item.get("entryType")).trim() : "LECTURE";

                if (sectionId == null || !validSections.contains(sectionId)) {
                    errors.add(entryError(i, "sectionId", "INVALID_SECTION", "Authoritative section not found in ACD-04"));
                    continue;
                }
                if (subjectId == null || !validSubjects.contains(subjectId)) {
                    errors.add(entryError(i, "subjectId", "INVALID_SUBJECT", "Authoritative subject not found in ACD-03"));
                    continue;
                }
                if (dayOfWeek == null || dayOfWeek < 1 || dayOfWeek > 7) {
                    errors.add(entryError(i, "dayOfWeek", "INVALID_DAY", "dayOfWeek must be between 1 and 7"));
                    continue;
                }

                LocalTime start;
                LocalTime end;
                if (periodSlotId != null) {
                    LocalTime[] times = validPeriodSlots.get(periodSlotId);
                    if (times == null) {
                        errors.add(entryError(i, "periodSlotId", "INVALID_PERIOD_SLOT", "Period slot not found for college"));
                        continue;
                    }
                    start = times[0];
                    end = times[1];
                } else {
                    try {
                        start = LocalTime.parse(String.valueOf(item.get("startTime")).trim());
                        end = LocalTime.parse(String.valueOf(item.get("endTime")).trim());
                    } catch (Exception ex) {
                        errors.add(entryError(i, "startTime", "INVALID_TIME", "Valid periodSlotId or startTime/endTime is required"));
                        continue;
                    }
                }
                if (!end.isAfter(start)) {
                    errors.add(entryError(i, "endTime", "INVALID_TIME_RANGE", "endTime must be after startTime"));
                    continue;
                }

                prepared.add(new PreparedRow(UUID.randomUUID(), sectionId, subjectId, periodSlotId, dayOfWeek.shortValue(), start, end, entryType));
            }

            if (!errors.isEmpty()) {
                // All-or-nothing: return per-entry errors and commit 0 rows
                Map<String, Object> fail = new LinkedHashMap<>();
                fail.put("success", false);
                fail.put("committed", 0);
                fail.put("errors", errors);
                return fail;
            }

            for (PreparedRow row : prepared) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO acd.timetable_entries " +
                        "(id, tenant_id, college_id, timetable_version_id, section_id, subject_id, period_slot_id, day_of_week, start_time, end_time, entry_type, created_by, updated_by, row_version) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)")) {
                    ps.setObject(1, row.id);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, collegeId);
                    ps.setObject(4, versionId);
                    ps.setObject(5, row.sectionId);
                    ps.setObject(6, row.subjectId);
                    ps.setObject(7, row.periodSlotId);
                    ps.setShort(8, row.dayOfWeek);
                    ps.setTime(9, Time.valueOf(row.startTime));
                    ps.setTime(10, Time.valueOf(row.endTime));
                    ps.setString(11, row.entryType);
                    ps.setObject(12, ctx.getUserId());
                    ps.setObject(13, ctx.getUserId());
                    ps.executeUpdate();
                }
            }

            int nextRowVersion = vRowVersion + 1;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.timetable_versions SET row_version = ?, updated_at = now(), updated_by = ? " +
                    "WHERE id = ? AND tenant_id = ? AND college_id = ?")) {
                ps.setInt(1, nextRowVersion);
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, versionId);
                ps.setObject(4, ctx.getTenantId());
                ps.setObject(5, collegeId);
                ps.executeUpdate();
            }

            writeAuditEvent(conn, ctx, collegeId, "TIMETABLE_ENTRIES_BULK_ADDED", versionId);

            Map<String, Object> ok = new LinkedHashMap<>();
            ok.put("success", true);
            ok.put("committed", prepared.size());
            ok.put("versionRowVersion", nextRowVersion);
            ok.put("errors", Collections.emptyList());

            saveIdempotency(conn, ctx.getTenantId(), collegeId, "POST", "POST:/versions/" + versionId + "/entries/bulk",
                    idempotencyKey, requestHash, 200, ok, ctx.getUserId());
            return ok;
        });
    }

    // -------------------------------------------------------------------------
    // 5. Truthful 5-State Validation (US-035..038)
    // -------------------------------------------------------------------------

    public Map<String, Object> validateVersion(UserSecurityContext ctx, UUID versionId) {
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleWrite(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            UUID timetableId = null;
            UUID termId = null;
            String vStatus = null;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT tv.timetable_id, t.term_id, tv.status " +
                    "FROM acd.timetable_versions tv " +
                    "JOIN acd.timetables t ON t.id = tv.timetable_id " +
                    "WHERE tv.id = ? AND tv.tenant_id = ? AND tv.college_id = ? AND tv.deleted_at IS NULL")) {
                ps.setObject(1, versionId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new TimetableNotFoundException("Timetable version not found: " + versionId);
                    }
                    timetableId = (UUID) rs.getObject("timetable_id");
                    termId = (UUID) rs.getObject("term_id");
                    vStatus = rs.getString("status");
                }
            }

            // Clear prior conflict rows for this version
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.timetable_conflicts SET deleted_at = now() WHERE timetable_version_id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, versionId);
                ps.setObject(2, ctx.getTenantId());
                ps.executeUpdate();
            }

            List<Map<String, Object>> activeEntries = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, section_id, subject_id, day_of_week, start_time, end_time, valid_from, valid_to " +
                    "FROM acd.timetable_entries WHERE timetable_version_id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, versionId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> e = new LinkedHashMap<>();
                        e.put("id", rs.getObject("id"));
                        e.put("section_id", rs.getObject("section_id"));
                        e.put("subject_id", rs.getObject("subject_id"));
                        e.put("day_of_week", rs.getShort("day_of_week"));
                        e.put("start_time", rs.getTime("start_time").toLocalTime());
                        e.put("end_time", rs.getTime("end_time").toLocalTime());
                        activeEntries.add(e);
                    }
                }
            }

            int batchOverlapConflicts = 0;
            for (int i = 0; i < activeEntries.size(); i++) {
                for (int j = i + 1; j < activeEntries.size(); j++) {
                    Map<String, Object> a = activeEntries.get(i);
                    Map<String, Object> b = activeEntries.get(j);
                    if (Objects.equals(a.get("section_id"), b.get("section_id"))
                            && Objects.equals(a.get("day_of_week"), b.get("day_of_week"))) {
                        LocalTime sA = (LocalTime) a.get("start_time");
                        LocalTime eA = (LocalTime) a.get("end_time");
                        LocalTime sB = (LocalTime) b.get("start_time");
                        LocalTime eB = (LocalTime) b.get("end_time");
                        if (sA.isBefore(eB) && sB.isBefore(eA)) {
                            batchOverlapConflicts++;
                            insertConflictRow(conn, ctx.getTenantId(), collegeId, versionId,
                                    "BATCH_SECTION_OVERLAP", (UUID) a.get("id"), (UUID) b.get("id"), "ERROR");
                        }
                    }
                }
            }

            String calendarState = checkAcd07Term(ctx.getTenantId(), termId);

            List<Map<String, Object>> checks = new ArrayList<>();
            checks.add(checkItem("BATCH_SECTION_OVERLAP", batchOverlapConflicts == 0 ? "PASSED" : "CONFLICT",
                    batchOverlapConflicts == 0 ? "No overlapping entries for the same batch/section" : batchOverlapConflicts + " batch/section overlap(s) detected"));
            checks.add(checkItem("CALENDAR_WORKING_DAY", calendarState,
                    "PASSED".equals(calendarState) ? "Term verified against ACD-07 Academic Calendar" : "ACD-07 Academic Calendar unavailable; calendar day check did not complete"));
            checks.add(checkItem("SUBJECT_PERIOD_RULES", "NOT_CHECKED", "Subject-period rules are HELD; not checked"));
            checks.add(checkItem("FACULTY_AVAILABILITY_AND_CLASH", "NOT_CHECKED", "Faculty Service (FAC-01) is not started; faculty availability has not been checked"));
            checks.add(checkItem("ROOM_ALLOCATION_AND_CLASH", "NOT_CHECKED", "No room-owning service exists; room availability has not been checked"));

            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("versionId", versionId.toString());
            summary.put("timetableId", timetableId.toString());
            summary.put("conflictCount", batchOverlapConflicts);
            summary.put("checks", checks);

            String summaryJson;
            try {
                summaryJson = MAPPER.writeValueAsString(summary);
            } catch (Exception ex) {
                summaryJson = "{}";
            }

            String nextStatus = ("DRAFT".equalsIgnoreCase(vStatus) || "VALIDATED".equalsIgnoreCase(vStatus))
                    ? (batchOverlapConflicts == 0 ? "VALIDATED" : "DRAFT")
                    : vStatus;

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.timetable_versions SET validation_summary = ?::jsonb, status = ?, updated_at = now(), updated_by = ? " +
                    "WHERE id = ? AND tenant_id = ? AND college_id = ?")) {
                ps.setString(1, summaryJson);
                ps.setString(2, nextStatus);
                ps.setObject(3, ctx.getUserId());
                ps.setObject(4, versionId);
                ps.setObject(5, ctx.getTenantId());
                ps.setObject(6, collegeId);
                ps.executeUpdate();
            }

            summary.put("status", nextStatus);
            return summary;
        });
    }

    // -------------------------------------------------------------------------
    // 6. Publish, Supersede & Clone (US-039..043)
    // -------------------------------------------------------------------------

    public Map<String, Object> publishVersion(UserSecurityContext ctx, UUID versionId, Integer expectedRowVersion,
                                              boolean confirm, String idempotencyKey, String requestHash) {
        if (!confirm) {
            throw new TimetableValidationException("Explicit confirmation (confirm=true) is required to publish");
        }
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requirePublishPermission(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            Map<String, Object> replay = checkIdempotency(conn, ctx.getTenantId(), collegeId,
                    "POST:/versions/" + versionId + "/publish", idempotencyKey, requestHash);
            if (replay != null) {
                return replay;
            }

            UUID timetableId = null;
            String vStatus = null;
            int rowVersion = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT timetable_id, status, row_version FROM acd.timetable_versions " +
                    "WHERE id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL FOR UPDATE")) {
                ps.setObject(1, versionId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new TimetableNotFoundException("Timetable version not found: " + versionId);
                    }
                    timetableId = (UUID) rs.getObject("timetable_id");
                    vStatus = rs.getString("status");
                    rowVersion = rs.getInt("row_version");
                }
            }

            if ("PUBLISHED".equalsIgnoreCase(vStatus) || "SUPERSEDED".equalsIgnoreCase(vStatus)) {
                throw new TimetableImmutableException("Version is already " + vStatus);
            }
            if (expectedRowVersion != null && expectedRowVersion != rowVersion) {
                throw new TimetableStaleVersionException("Stale version row_version: expected " + expectedRowVersion + ", actual " + rowVersion);
            }

            // Supersede any existing PUBLISHED version
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.timetable_versions " +
                    "SET status = 'SUPERSEDED', superseded_at = now(), superseded_by_version_id = ?, updated_at = now(), updated_by = ? " +
                    "WHERE timetable_id = ? AND tenant_id = ? AND college_id = ? AND status = 'PUBLISHED' AND deleted_at IS NULL")) {
                ps.setObject(1, versionId);
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, timetableId);
                ps.setObject(4, ctx.getTenantId());
                ps.setObject(5, collegeId);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.timetable_versions " +
                    "SET status = 'PUBLISHED', published_at = now(), published_by = ?, row_version = row_version + 1, updated_at = now(), updated_by = ? " +
                    "WHERE id = ? AND tenant_id = ? AND college_id = ?")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, versionId);
                ps.setObject(4, ctx.getTenantId());
                ps.setObject(5, collegeId);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.timetables SET status = 'PUBLISHED', row_version = row_version + 1, updated_at = now(), updated_by = ? " +
                    "WHERE id = ? AND tenant_id = ? AND college_id = ?")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, timetableId);
                ps.setObject(3, ctx.getTenantId());
                ps.setObject(4, collegeId);
                ps.executeUpdate();
            }

            writeAuditEvent(conn, ctx, collegeId, "TIMETABLE_PUBLISHED", versionId);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("published", true);
            res.put("timetableId", timetableId.toString());
            res.put("versionId", versionId.toString());
            res.put("status", "PUBLISHED");

            saveIdempotency(conn, ctx.getTenantId(), collegeId, "POST", "POST:/versions/" + versionId + "/publish",
                    idempotencyKey, requestHash, 200, res, ctx.getUserId());
            return res;
        });
    }

    public Map<String, Object> clonePublishedToNewDraft(UserSecurityContext ctx, UUID timetableId,
                                                        String idempotencyKey, String requestHash) {
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleWrite(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            Map<String, Object> replay = checkIdempotency(conn, ctx.getTenantId(), collegeId,
                    "POST:/timetables/" + timetableId + "/clone", idempotencyKey, requestHash);
            if (replay != null) {
                return replay;
            }

            UUID sourceVersionId = null;
            UUID templateId = null;
            int maxVersionNo = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, period_template_id FROM acd.timetable_versions " +
                    "WHERE timetable_id = ? AND tenant_id = ? AND college_id = ? AND status = 'PUBLISHED' AND deleted_at IS NULL " +
                    "ORDER BY version_no DESC LIMIT 1")) {
                ps.setObject(1, timetableId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        sourceVersionId = (UUID) rs.getObject("id");
                        templateId = (UUID) rs.getObject("period_template_id");
                    }
                }
            }
            if (sourceVersionId == null) {
                throw new TimetableNotFoundException("No PUBLISHED version found to clone for timetable: " + timetableId);
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COALESCE(MAX(version_no), 0) FROM acd.timetable_versions WHERE timetable_id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, timetableId);
                ps.setObject(2, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        maxVersionNo = rs.getInt(1);
                    }
                }
            }

            int nextVersionNo = maxVersionNo + 1;
            UUID newVersionId = UUID.randomUUID();

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO acd.timetable_versions " +
                    "(id, tenant_id, college_id, timetable_id, version_no, status, period_template_id, change_note, created_by, updated_by, row_version) " +
                    "VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, 1)")) {
                ps.setObject(1, newVersionId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                ps.setObject(4, timetableId);
                ps.setInt(5, nextVersionNo);
                ps.setObject(6, templateId);
                ps.setString(7, "Cloned from published version");
                ps.setObject(8, ctx.getUserId());
                ps.setObject(9, ctx.getUserId());
                ps.executeUpdate();
            }

            // Copy entries (preserving legacy labels read-only, never duplicating faculty/room masters)
            int copied;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO acd.timetable_entries " +
                    "(id, tenant_id, college_id, timetable_version_id, section_id, subject_id, period_slot_id, " +
                    " day_of_week, start_time, end_time, entry_type, valid_from, valid_to, legacy_faculty_label, legacy_room_label, created_by, updated_by, row_version) " +
                    "SELECT gen_random_uuid(), tenant_id, college_id, ?, section_id, subject_id, period_slot_id, " +
                    " day_of_week, start_time, end_time, entry_type, valid_from, valid_to, legacy_faculty_label, legacy_room_label, ?, ?, 1 " +
                    "FROM acd.timetable_entries WHERE timetable_version_id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, newVersionId);
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, ctx.getUserId());
                ps.setObject(4, sourceVersionId);
                ps.setObject(5, ctx.getTenantId());
                ps.setObject(6, collegeId);
                copied = ps.executeUpdate();
            }

            writeAuditEvent(conn, ctx, collegeId, "TIMETABLE_CLONED", newVersionId);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("cloned", true);
            res.put("timetableId", timetableId.toString());
            res.put("sourceVersionId", sourceVersionId.toString());
            res.put("newVersionId", newVersionId.toString());
            res.put("versionNo", nextVersionNo);
            res.put("status", "DRAFT");
            res.put("copiedEntries", copied);

            saveIdempotency(conn, ctx.getTenantId(), collegeId, "POST", "POST:/timetables/" + timetableId + "/clone",
                    idempotencyKey, requestHash, 201, res, ctx.getUserId());
            return res;
        });
    }

    // -------------------------------------------------------------------------
    // 7. Faculty Read-Only My Timetable (US-064, US-065)
    // -------------------------------------------------------------------------

    /**
     * Returns published timetable entries assigned to the signed-in Faculty user
     * (resolved strictly from trusted Gateway X-User-Id via iam.user_profiles -> hrm.employees,
     * never from client parameters or free-text labels).
     */
    public Map<String, Object> getFacultyMyTimetable(UserSecurityContext ctx) {
        return ctx.executeInTransaction(connectionManager, conn -> {
            ctx.requireScheduleView(conn);
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            UUID employeeId = null;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT e.id AS employee_id " +
                    "FROM iam.user_profiles up " +
                    "JOIN hrm.employees e ON e.person_id = up.person_id AND e.tenant_id = up.tenant_id " +
                    "WHERE up.id = ? AND up.tenant_id = ? AND up.college_id = ? " +
                    "  AND up.deleted_at IS NULL AND e.deleted_at IS NULL " +
                    "LIMIT 1")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        employeeId = (UUID) rs.getObject("employee_id");
                    }
                }
            }

            boolean collegeHasEmployeeAssignments = false;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT EXISTS (" +
                    "  SELECT 1 FROM acd.timetable_entries te " +
                    "  JOIN acd.timetable_versions tv ON tv.id = te.timetable_version_id " +
                    "  WHERE te.tenant_id = ? AND te.college_id = ? AND te.deleted_at IS NULL " +
                    "    AND tv.deleted_at IS NULL AND tv.status = 'PUBLISHED' AND te.employee_id IS NOT NULL" +
                    ")")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, collegeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        collegeHasEmployeeAssignments = rs.getBoolean(1);
                    }
                }
            }

            List<Map<String, Object>> entries = new ArrayList<>();
            if (employeeId != null) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT te.id, te.timetable_version_id, t.id AS timetable_id, t.name AS timetable_name, " +
                        "       tv.version_no, te.day_of_week, te.start_time, te.end_time, te.entry_type, " +
                        "       te.section_id, cs.section_code, b.name AS batch_name, " +
                        "       te.subject_id, s.code AS subject_code, s.name AS subject_name, " +
                        "       te.period_slot_id, ps.slot_code, ps.label AS slot_label " +
                        "FROM acd.timetable_entries te " +
                        "JOIN acd.timetable_versions tv ON tv.id = te.timetable_version_id " +
                        "  AND tv.tenant_id = te.tenant_id AND tv.college_id = te.college_id " +
                        "JOIN acd.timetables t ON t.id = tv.timetable_id " +
                        "  AND t.tenant_id = tv.tenant_id AND t.college_id = tv.college_id " +
                        "LEFT JOIN acd.course_sections cs ON cs.id = te.section_id " +
                        "LEFT JOIN acd.batches b ON b.id = cs.batch_id " +
                        "LEFT JOIN acd.subjects s ON s.id = te.subject_id " +
                        "LEFT JOIN acd.timetable_period_slots ps ON ps.id = te.period_slot_id " +
                        "WHERE te.tenant_id = ? AND te.college_id = ? AND te.employee_id = ? " +
                        "  AND te.deleted_at IS NULL AND tv.deleted_at IS NULL AND t.deleted_at IS NULL " +
                        "  AND tv.status = 'PUBLISHED' AND t.status = 'PUBLISHED' " +
                        "ORDER BY te.day_of_week, te.start_time")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, collegeId);
                    ps.setObject(3, employeeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("timetableId", rs.getObject("timetable_id").toString());
                            row.put("timetableName", rs.getString("timetable_name"));
                            row.put("timetableVersionId", rs.getObject("timetable_version_id").toString());
                            row.put("versionNo", rs.getInt("version_no"));
                            row.put("dayOfWeek", rs.getInt("day_of_week"));
                            row.put("startTime", rs.getTime("start_time").toLocalTime().toString());
                            row.put("endTime", rs.getTime("end_time").toLocalTime().toString());
                            row.put("entryType", rs.getString("entry_type"));
                            row.put("sectionId", rs.getObject("section_id") != null ? rs.getObject("section_id").toString() : null);
                            row.put("sectionCode", rs.getString("section_code"));
                            row.put("batchName", rs.getString("batch_name"));
                            row.put("subjectId", rs.getObject("subject_id") != null ? rs.getObject("subject_id").toString() : null);
                            row.put("subjectCode", rs.getString("subject_code"));
                            row.put("subjectName", rs.getString("subject_name"));
                            row.put("periodSlotId", rs.getObject("period_slot_id") != null ? rs.getObject("period_slot_id").toString() : null);
                            row.put("slotCode", rs.getString("slot_code"));
                            row.put("slotLabel", rs.getString("slot_label"));
                            entries.add(row);
                        }
                    }
                }
            }

            String state;
            if (!entries.isEmpty()) {
                state = "ASSIGNED";
            } else if (employeeId == null && !collegeHasEmployeeAssignments) {
                state = "UNAVAILABLE";
            } else {
                state = "EMPTY";
            }

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("state", state);
            out.put("employeeId", employeeId != null ? employeeId.toString() : null);
            out.put("collegeId", collegeId.toString());
            out.put("entries", entries);
            out.put("notice", "Assignments are shown as recorded in the timetable. They are not checked against faculty availability.");
            out.put("readOnly", true);
            return out;
        });
    }

    // -------------------------------------------------------------------------
    // 8. Batched Read Contract for ACD-06 Attendance (US-069, US-072, US-073)
    // -------------------------------------------------------------------------

    /**
     * Returns published timetable entry IDs and minimal slot metadata for a subject (and optional section)
     * within the caller's trusted tenant and college under FORCE RLS.
     */
    public Map<String, Object> listAttendanceEntriesBySubject(UserSecurityContext ctx, UUID subjectId, UUID sectionId) {
        if (subjectId == null) {
            throw new TimetableValidationException("subjectId is required");
        }
        return ctx.executeInTransaction(connectionManager, conn -> {
            boolean allowed = ctx.hasPermission(conn, "acd09.view")
                    || ctx.hasPermission(conn, "acd09.view.all")
                    || ctx.hasPermission(conn, "acd09.view.own")
                    || ctx.hasPermission(conn, "acd08.view")
                    || ctx.hasPermission(conn, "acd08.write");
            if (!allowed) {
                throw new TimetableForbiddenException("Missing required permission (acd09.view* or acd08.view|write)");
            }
            UUID collegeId = ctx.resolveEffectiveCollegeId(conn);

            StringBuilder sql = new StringBuilder(
                    "SELECT te.id, te.timetable_version_id, te.section_id, te.subject_id, " +
                    "       te.day_of_week, te.start_time, te.end_time " +
                    "FROM acd.timetable_entries te " +
                    "JOIN acd.timetable_versions tv ON tv.id = te.timetable_version_id " +
                    "  AND tv.tenant_id = te.tenant_id AND tv.college_id = te.college_id " +
                    "JOIN acd.timetables t ON t.id = tv.timetable_id " +
                    "  AND t.tenant_id = tv.tenant_id AND t.college_id = tv.college_id " +
                    "WHERE te.tenant_id = ? AND te.college_id = ? AND te.subject_id = ? " +
                    "  AND te.deleted_at IS NULL AND tv.deleted_at IS NULL AND t.deleted_at IS NULL " +
                    "  AND tv.status = 'PUBLISHED' AND t.status = 'PUBLISHED' ");
            if (sectionId != null) {
                sql.append("AND te.section_id = ? ");
            }
            sql.append("ORDER BY te.day_of_week, te.start_time");

            List<Map<String, Object>> entries = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, collegeId);
                ps.setObject(3, subjectId);
                if (sectionId != null) {
                    ps.setObject(4, sectionId);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getObject("id").toString());
                        row.put("timetableVersionId", rs.getObject("timetable_version_id").toString());
                        row.put("sectionId", rs.getObject("section_id") != null ? rs.getObject("section_id").toString() : null);
                        row.put("subjectId", rs.getObject("subject_id") != null ? rs.getObject("subject_id").toString() : null);
                        row.put("dayOfWeek", rs.getInt("day_of_week"));
                        row.put("startTime", rs.getTime("start_time").toLocalTime().toString());
                        row.put("endTime", rs.getTime("end_time").toLocalTime().toString());
                        entries.add(row);
                    }
                }
            }

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("subjectId", subjectId.toString());
            out.put("sectionId", sectionId != null ? sectionId.toString() : null);
            out.put("collegeId", collegeId.toString());
            out.put("entries", entries);
            return out;
        });
    }

    // -------------------------------------------------------------------------
    // Helpers: Idempotency, Audit, ACD-07 Check
    // -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private Map<String, Object> checkIdempotency(Connection conn, UUID tenantId, UUID collegeId, String endpointPath,
                                                 String idempotencyKey, String requestHash) throws SQLException {
        if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            return null;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT request_hash, response_body::text AS body FROM acd.timetable_idempotency_keys " +
                "WHERE tenant_id = ? AND college_id = ? AND endpoint_path = ? AND idempotency_key = ?")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, endpointPath);
            ps.setString(4, idempotencyKey.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String storedHash = rs.getString("request_hash");
                    if (!Objects.equals(storedHash, requestHash)) {
                        throw new IdempotencyConflictException("Idempotency-Key reused with different request payload");
                    }
                    try {
                        return MAPPER.readValue(rs.getString("body"), Map.class);
                    } catch (Exception e) {
                        return Collections.singletonMap("replayed", true);
                    }
                }
            }
        }
        return null;
    }

    private void saveIdempotency(Connection conn, UUID tenantId, UUID collegeId, String method, String endpointPath,
                                 String idempotencyKey, String requestHash, int status, Map<String, Object> body, UUID actorId) throws SQLException {
        if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            return;
        }
        String json;
        try {
            json = MAPPER.writeValueAsString(body);
        } catch (Exception e) {
            json = "{}";
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO acd.timetable_idempotency_keys " +
                "(id, tenant_id, college_id, idempotency_key, http_method, endpoint_path, request_hash, response_status, response_body, created_by) " +
                "VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?) " +
                "ON CONFLICT (tenant_id, college_id, endpoint_path, idempotency_key) DO NOTHING")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, idempotencyKey.trim());
            ps.setString(4, method);
            ps.setString(5, endpointPath);
            ps.setString(6, requestHash);
            ps.setInt(7, status);
            ps.setString(8, json);
            ps.setObject(9, actorId);
            ps.executeUpdate();
        }
    }

    private void writeAuditEvent(Connection conn, UserSecurityContext ctx, UUID collegeId, String action, UUID entityId) throws SQLException {
        // Shared audit.events without row payloads (US-043)
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO audit.events (id, tenant_id, college_id, event_time, action, principal_id, principal_type, resource_type, resource_id, status, severity, detail, created_at, created_by) " +
                "VALUES (gen_random_uuid(), ?, ?, now(), ?, ?, 'USER', 'TIMETABLE', ?, 'SUCCESS', 'INFO', ?::jsonb, now(), ?)")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, collegeId);
            ps.setString(3, action);
            ps.setObject(4, ctx.getUserId());
            ps.setObject(5, entityId);
            ps.setString(6, "{\"college_id\":\"" + collegeId + "\",\"role\":\"" + ctx.getRole() + "\"}");
            ps.setObject(7, ctx.getUserId());
            ps.executeUpdate();
        } catch (SQLException ex) {
            if (!"42P01".equals(ex.getSQLState())) {
                throw ex;
            }
        }
    }

    private String checkAcd07Term(UUID tenantId, UUID termId) {
        if (termId == null || calendarServiceBaseUrl == null || calendarServiceBaseUrl.trim().isEmpty()) {
            return "DEPENDENCY_UNAVAILABLE";
        }
        try {
            URL url = new URL(calendarServiceBaseUrl + "/api/v1/academics/terms/" + termId);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(2000);
            conn.setRequestProperty("X-Tenant-Id", tenantId.toString());
            conn.setRequestProperty("X-User-Role", "PRINCIPAL");
            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    while (br.readLine() != null) { /* consume */ }
                }
                return "PASSED";
            }
            return code == 404 ? "CONFLICT" : "DEPENDENCY_UNAVAILABLE";
        } catch (Exception e) {
            return "DEPENDENCY_UNAVAILABLE";
        }
    }

    private void insertConflictRow(Connection conn, UUID tenantId, UUID collegeId, UUID versionId,
                                   String type, UUID entryA, UUID entryB, String severity) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO acd.timetable_conflicts " +
                "(id, tenant_id, college_id, timetable_version_id, conflict_type, entry_a_id, entry_b_id, severity, row_version) " +
                "VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?, ?, 1)")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, versionId);
            ps.setString(4, type);
            ps.setObject(5, entryA);
            ps.setObject(6, entryB);
            ps.setString(7, severity);
            ps.executeUpdate();
        }
    }

    private Set<UUID> loadValidIds(Connection conn, String sql, UUID tenantId) throws SQLException {
        Set<UUID> set = new HashSet<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    set.add((UUID) rs.getObject(1));
                }
            }
        }
        return set;
    }

    private Map<UUID, LocalTime[]> loadPeriodSlots(Connection conn, UUID tenantId, UUID collegeId) throws SQLException {
        Map<UUID, LocalTime[]> map = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, start_time, end_time FROM acd.timetable_period_slots " +
                "WHERE tenant_id = ? AND college_id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put((UUID) rs.getObject("id"), new LocalTime[]{
                            rs.getTime("start_time").toLocalTime(),
                            rs.getTime("end_time").toLocalTime()
                    });
                }
            }
        }
        return map;
    }

    private static UUID parseUuid(Object val) {
        if (val == null) return null;
        try {
            String s = String.valueOf(val).trim();
            return s.isEmpty() ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Map<String, Object> entryError(int index, String field, String code, String message) {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("index", index);
        err.put("field", field);
        err.put("code", code);
        err.put("message", message);
        return err;
    }

    private static Map<String, Object> checkItem(String code, String status, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("status", status);
        m.put("message", message);
        return m;
    }

    private static class PreparedRow {
        final UUID id;
        final UUID sectionId;
        final UUID subjectId;
        final UUID periodSlotId;
        final short dayOfWeek;
        final LocalTime startTime;
        final LocalTime endTime;
        final String entryType;

        PreparedRow(UUID id, UUID sectionId, UUID subjectId, UUID periodSlotId, short dayOfWeek,
                    LocalTime startTime, LocalTime endTime, String entryType) {
            this.id = id;
            this.sectionId = sectionId;
            this.subjectId = subjectId;
            this.periodSlotId = periodSlotId;
            this.dayOfWeek = dayOfWeek;
            this.startTime = startTime;
            this.endTime = endTime;
            this.entryType = entryType;
        }
    }
}
