package com.campx.cadm.auditcompliance.service;

import com.campx.cadm.auditcompliance.audit.DurableAuditWriter;
import com.campx.cadm.auditcompliance.config.DatabaseConnectionManager;
import com.campx.cadm.auditcompliance.persistence.Cadm07WorkflowRepository;
import com.campx.cadm.auditcompliance.security.Cadm07PermissionDeniedException;
import com.campx.cadm.auditcompliance.security.Cadm07PermissionMatrix;
import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;
import com.campx.cadm.auditcompliance.security.UserSecurityContext;
import com.campx.cadm.auditcompliance.storage.DocumentStorageClient;
import com.campx.cadm.auditcompliance.util.SimpleJsonParser;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * HELD workflow capabilities: history, evidence, remediation, notes, export orchestration.
 */
public class Cadm07WorkflowService {

    public static final String MSG_HISTORY_EMPTY = "No compliance activity matches the selected scope.";
    public static final String MSG_HISTORY_DENIED = "Compliance Activity History is not permitted for this role.";
    public static final String MSG_CONCURRENCY = "The record was changed by another user. Refresh and retry.";
    public static final String MSG_SOD = "Separation of duties violated for this evidence action.";
    public static final String MSG_NOTES_IMMUTABLE = "Closed investigation notes are immutable.";

    private final DatabaseConnectionManager db;
    private final Cadm07WorkflowRepository repo;
    private final DocumentStorageClient storageClient;
    private final Cadm07DomainService domain;
    private volatile boolean storageEnabled = true;

    public Cadm07WorkflowService(DatabaseConnectionManager db, Cadm07DomainService domain) {
        this(db, domain, new Cadm07WorkflowRepository(), new DocumentStorageClient());
    }

    public Cadm07WorkflowService(
            DatabaseConnectionManager db,
            Cadm07DomainService domain,
            Cadm07WorkflowRepository repo,
            DocumentStorageClient storageClient) {
        this.db = db;
        this.domain = domain;
        this.repo = repo;
        this.storageClient = storageClient;
    }

    public void setStorageEnabled(boolean enabled) {
        this.storageEnabled = enabled;
    }

    public Map<String, Object> listHistory(CollegeScopeGuard.Scope scope, Map<String, String> filters) {
        boolean all = canHistoryAll(scope);
        boolean own = canHistoryOwn(scope);
        if (!all && !own) {
            domain.auditAction(scope, DurableAuditWriter.ACTION_HISTORY_DENIED, scope.collegeId.toString(),
                    "DENIED", "role=" + scope.roleCode);
            throw new Cadm07PermissionDeniedException(Cadm07PermissionMatrix.HISTORY_VIEW_OWN);
        }
        if (all) {
            domain.requireDbPermission(scope, Cadm07PermissionMatrix.HISTORY_VIEW_ALL);
        } else {
            domain.requireDbPermission(scope, Cadm07PermissionMatrix.HISTORY_VIEW_OWN);
        }
        Map<String, String> paging = domain.normalizePagingFilters(filters);
        Cadm07DomainService.validateFilters(filters, Cadm07DomainService.historyFilters());
        final int page = Integer.parseInt(paging.get("page"));
        final int pageSize = Integer.parseInt(paging.get("pageSize"));
        final int offset = (page - 1) * pageSize;
        Instant to = parseInstant(filters.get("to"), Instant.now());
        Instant from = parseInstant(filters.get("from"), to.minus(90, ChronoUnit.DAYS));
        final String activityCode = blank(filters.get("activityCode"));
        final UUID ownOnly = all ? null : scope.userId;
        final Instant fromF = from;
        final Instant toF = to;

        if (db == null) {
            Map<String, Object> empty = basePage(scope, page, pageSize);
            empty.put("items", new ArrayList<Map<String, Object>>());
            empty.put("message", MSG_HISTORY_EMPTY);
            empty.put("historyEnabled", Boolean.TRUE);
            return empty;
        }

        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        List<Map<String, Object>> items = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> execute(Connection conn) throws SQLException {
                return repo.listActivity(conn, scope.tenantId, scope.collegeId, ownOnly, fromF, toF, activityCode, pageSize, offset);
            }
        });
        domain.auditAction(scope, DurableAuditWriter.ACTION_HISTORY_VIEW, scope.collegeId.toString(), "SUCCESS",
                all ? "scope=college" : "scope=own");
        Map<String, Object> out = basePage(scope, page, pageSize);
        out.put("items", items);
        out.put("totalItems", Integer.valueOf(items.size()));
        out.put("historyEnabled", Boolean.TRUE);
        out.put("scopeMode", all ? "COLLEGE" : "OWN");
        if (items.isEmpty()) {
            out.put("message", MSG_HISTORY_EMPTY);
        }
        return out;
    }

    public Map<String, Object> submitEvidence(CollegeScopeGuard.Scope scope, String bodyJson) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.EVIDENCE_SUBMIT);
        Map<String, Object> body = parseBody(bodyJson);
        String controlRef = required(body, "controlRef");
        String controlVersion = stringVal(body.get("controlVersion"));
        String fileName = required(body, "fileName");
        String mimeType = required(body, "mimeType");
        String contentBase64 = required(body, "contentBase64");
        // Authoritative size from decoded payload — client sizeBytes estimates often ignore Base64 padding.
        long sizeBytes = decodedBase64Length(contentBase64);
        if (sizeBytes <= 0L) {
            throw new IllegalArgumentException("contentBase64 must decode to a positive byte length");
        }
        if (db == null) {
            throw new IllegalStateException("CADM07_DB_UNAVAILABLE");
        }

        UUID documentId;
        if (storageEnabled) {
            try {
                Map<String, Object> stored = storageClient.registerCadmEvidence(
                        scope.tenantId, scope.collegeId, scope.userId, scope.roleCode,
                        controlRef, fileName, mimeType, sizeBytes, contentBase64);
                documentId = UUID.fromString(String.valueOf(stored.get("documentId")));
                if (stored.get("sizeBytes") instanceof Number) {
                    sizeBytes = ((Number) stored.get("sizeBytes")).longValue();
                }
                if (stored.get("mimeType") != null) {
                    mimeType = String.valueOf(stored.get("mimeType"));
                }
            } catch (Exception ex) {
                throw new IllegalStateException("CADM07_STORAGE_UNAVAILABLE", ex);
            }
        } else {
            documentId = UUID.randomUUID();
        }

        final UUID docId = documentId;
        final String mime = mimeType;
        final long size = sizeBytes;
        final String submissionRef = "EVD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        final String controlVersionF = controlVersion;
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        UUID submissionId;
        try {
            submissionId = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<UUID>() {
                @Override
                public UUID execute(Connection conn) throws SQLException {
                    UUID id = repo.insertEvidenceSubmission(
                            conn, scope.tenantId, scope.collegeId, null, submissionRef, controlRef, controlVersionF,
                            docId, scope.userId, scope.roleCode, fileName, mime, size);
                    UUID auditId = DurableAuditWriter.append(
                            conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_EVIDENCE_SUBMIT,
                            id.toString(), "SUCCESS", "submissionRef=" + submissionRef);
                    repo.insertActivity(conn, scope.tenantId, scope.collegeId, scope.userId, scope.roleCode,
                            "EVIDENCE_SUBMIT", "CADM07", id.toString(), "SUCCESS", auditId, controlRef);
                    return id;
                }
            });
        } catch (RuntimeException ex) {
            // Storage succeeded but metadata failed — fail closed with document id for STM-06 orphan reconciliation.
            throw new IllegalStateException(
                    "CADM07_EVIDENCE_METADATA_FAILED:documentId=" + docId
                            + " (STM-06 retains bytes until orphan/legal-hold reconciliation)",
                    ex);
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("submissionId", submissionId.toString());
        out.put("submissionRef", submissionRef);
        out.put("documentId", documentId.toString());
        out.put("status", "SUBMITTED");
        out.put("collegeId", scope.collegeId.toString());
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> reviewEvidence(CollegeScopeGuard.Scope scope, String bodyJson) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.EVIDENCE_REVIEW);
        Map<String, Object> body = parseBody(bodyJson);
        UUID submissionId = UUID.fromString(required(body, "submissionId"));
        String decision = required(body, "decision").toUpperCase();
        String reason = required(body, "reason");
        if (!("ACCEPTED".equals(decision) || "REJECTED".equals(decision) || "MORE_INFO_REQUIRED".equals(decision))) {
            throw new IllegalArgumentException("Invalid decision");
        }
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");

        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        final String decisionF = decision;
        final String reasonF = reason;
        Map<String, Object> result = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Map<String, Object> submission = repo.getEvidenceSubmission(conn, scope.tenantId, scope.collegeId, submissionId);
                if (submission == null) {
                    throw new IllegalArgumentException("Evidence submission not found");
                }
                String submitter = String.valueOf(submission.get("submitterUserId"));
                if (scope.userId.toString().equals(submitter)) {
                    DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_EVIDENCE_DENIED,
                            submissionId.toString(), "DENIED", "self_review");
                    throw new IllegalStateException("CADM07_SOD_VIOLATION:" + MSG_SOD);
                }
                // Owner decision: R04/R31 and Faculty require explicit reviewer assignment for review.
                if (!repo.hasActiveGrant(conn, scope.tenantId, scope.collegeId, scope.userId, "EVIDENCE_REVIEWER")) {
                    DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_EVIDENCE_DENIED,
                            submissionId.toString(), "DENIED", "missing_reviewer_grant");
                    throw new Cadm07PermissionDeniedException(Cadm07PermissionMatrix.EVIDENCE_REVIEW);
                }
                int version = ((Number) submission.get("rowVersion")).intValue();
                String newStatus = "MORE_INFO_REQUIRED".equals(decisionF) ? "MORE_INFO_REQUIRED"
                        : ("ACCEPTED".equals(decisionF) ? "IN_REVIEW" : "REJECTED");
                if ("ACCEPTED".equals(decisionF)) {
                    // Recommend only until separate approver finalizes
                    newStatus = "IN_REVIEW";
                }
                if (!repo.lockAndUpdateEvidenceStatus(conn, scope.tenantId, scope.collegeId, submissionId, version, newStatus, true)) {
                    throw new IllegalStateException("CADM07_CONCURRENCY:" + MSG_CONCURRENCY);
                }
                repo.insertEvidenceReview(conn, scope.tenantId, scope.collegeId, submissionId,
                        scope.userId, scope.roleCode, decisionF, reasonF);
                UUID auditId = DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_EVIDENCE_REVIEW,
                        submissionId.toString(), "SUCCESS", "decision=" + decisionF);
                repo.insertActivity(conn, scope.tenantId, scope.collegeId, scope.userId, scope.roleCode,
                        "EVIDENCE_REVIEW", "CADM07", submissionId.toString(), decisionF, auditId, null);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("submissionId", submissionId.toString());
                out.put("decision", decisionF);
                out.put("status", newStatus);
                out.put("httpSuccess", Boolean.TRUE);
                return out;
            }
        });
        return result;
    }

    public Map<String, Object> approveEvidence(CollegeScopeGuard.Scope scope, String bodyJson) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.EVIDENCE_APPROVE);
        Map<String, Object> body = parseBody(bodyJson);
        UUID submissionId = UUID.fromString(required(body, "submissionId"));
        String outcome = required(body, "outcome").toUpperCase();
        String reason = required(body, "reason");
        if (!("ACCEPTED".equals(outcome) || "REJECTED".equals(outcome))) {
            throw new IllegalArgumentException("Invalid outcome");
        }
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");

        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Map<String, Object> submission = repo.getEvidenceSubmission(conn, scope.tenantId, scope.collegeId, submissionId);
                if (submission == null) throw new IllegalArgumentException("Evidence submission not found");
                if (scope.userId.toString().equals(String.valueOf(submission.get("submitterUserId")))) {
                    throw new IllegalStateException("CADM07_SOD_VIOLATION:" + MSG_SOD);
                }
                if (!repo.hasActiveGrant(conn, scope.tenantId, scope.collegeId, scope.userId, "EVIDENCE_APPROVER")) {
                    throw new Cadm07PermissionDeniedException(Cadm07PermissionMatrix.EVIDENCE_APPROVE);
                }
                int version = ((Number) submission.get("rowVersion")).intValue();
                if (!repo.lockAndUpdateEvidenceStatus(conn, scope.tenantId, scope.collegeId, submissionId, version, outcome, true)) {
                    throw new IllegalStateException("CADM07_CONCURRENCY:" + MSG_CONCURRENCY);
                }
                repo.insertEvidenceReview(conn, scope.tenantId, scope.collegeId, submissionId,
                        scope.userId, scope.roleCode, outcome, reason);
                DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_EVIDENCE_APPROVE,
                        submissionId.toString(), "SUCCESS", "outcome=" + outcome);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("submissionId", submissionId.toString());
                out.put("status", outcome);
                out.put("httpSuccess", Boolean.TRUE);
                return out;
            }
        });
    }

    public Map<String, Object> downloadEvidence(CollegeScopeGuard.Scope scope, String submissionIdRaw) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.EVIDENCE_DOWNLOAD);
        UUID submissionId = UUID.fromString(submissionIdRaw);
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        Map<String, Object> submission = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Map<String, Object> row = repo.getEvidenceSubmission(conn, scope.tenantId, scope.collegeId, submissionId);
                if (row == null) throw new IllegalArgumentException("Evidence submission not found");
                if ("R08".equals(scope.roleCode)) {
                    UUID trustedDept = resolveTrustedDepartment(scope);
                    Object dept = row.get("departmentId");
                    if (trustedDept == null || dept == null || !trustedDept.toString().equals(String.valueOf(dept))) {
                        DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_DEPARTMENT_DENIED,
                                submissionId.toString(), "DENIED", "hod_dept_mismatch");
                        throw new Cadm07PermissionDeniedException(Cadm07PermissionMatrix.EVIDENCE_DOWNLOAD);
                    }
                }
                DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_EVIDENCE_DOWNLOAD,
                        submissionId.toString(), "SUCCESS", "download");
                return row;
            }
        });
        UUID documentId = UUID.fromString(String.valueOf(submission.get("documentId")));
        try {
            Map<String, Object> token = storageClient.createSignedDownload(
                    scope.tenantId, scope.collegeId, scope.userId, scope.roleCode, documentId);
            token.put("submissionId", submissionId.toString());
            token.put("httpSuccess", Boolean.TRUE);
            return token;
        } catch (Exception ex) {
            throw new IllegalStateException("CADM07_STORAGE_UNAVAILABLE", ex);
        }
    }

    public Map<String, Object> exportEvidenceZip(CollegeScopeGuard.Scope scope, String bodyJson) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.EVIDENCE_EXPORT);
        Map<String, Object> body = parseBody(bodyJson);
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");
        final UUID trustedDept = "R08".equals(scope.roleCode) ? resolveTrustedDepartment(scope) : null;
        if ("R08".equals(scope.roleCode) && trustedDept == null) {
            throw new Cadm07PermissionDeniedException(Cadm07PermissionMatrix.EVIDENCE_EXPORT);
        }
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        List<Map<String, Object>> submissions = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> execute(Connection conn) throws SQLException {
                return repo.listEvidenceSubmissions(conn, scope.tenantId, scope.collegeId, trustedDept, 500, 0);
            }
        });
        java.util.LinkedHashMap<String, String> submissionToDoc = new java.util.LinkedHashMap<String, String>();
        java.util.LinkedHashSet<String> allowedDocs = new java.util.LinkedHashSet<String>();
        for (Map<String, Object> s : submissions) {
            Object sid = s.get("submissionId");
            if (sid == null) {
                sid = s.get("id");
            }
            Object doc = s.get("documentId");
            if (doc != null) {
                String docId = String.valueOf(doc);
                allowedDocs.add(docId);
                if (sid != null) {
                    submissionToDoc.put(String.valueOf(sid), docId);
                }
            }
        }
        List<String> documentIds = new ArrayList<String>();
        if (body.get("documentIds") instanceof List) {
            for (Object o : (List<?>) body.get("documentIds")) {
                String id = String.valueOf(o);
                // Enforce college + HOD department ACL on every requested ZIP entry.
                if (!allowedDocs.contains(id)) {
                    domain.auditAction(scope, DurableAuditWriter.ACTION_DEPARTMENT_DENIED,
                            id, "DENIED", "zip_entry_acl");
                    throw new Cadm07PermissionDeniedException(Cadm07PermissionMatrix.EVIDENCE_EXPORT);
                }
                documentIds.add(id);
            }
        } else if (body.get("submissionIds") instanceof List) {
            for (Object o : (List<?>) body.get("submissionIds")) {
                String sid = String.valueOf(o);
                String docId = submissionToDoc.get(sid);
                if (docId == null) {
                    domain.auditAction(scope, DurableAuditWriter.ACTION_DEPARTMENT_DENIED,
                            sid, "DENIED", "zip_submission_acl");
                    throw new Cadm07PermissionDeniedException(Cadm07PermissionMatrix.EVIDENCE_EXPORT);
                }
                documentIds.add(docId);
            }
        } else {
            documentIds.addAll(allowedDocs);
        }
        if (documentIds.isEmpty()) {
            throw new IllegalArgumentException("No authorised evidence documents available for ZIP export");
        }
        try {
            Map<String, Object> zip = storageClient.createZipExport(
                    scope.tenantId, scope.collegeId, scope.userId, scope.roleCode, trustedDept, documentIds);
            domain.auditAction(scope, DurableAuditWriter.ACTION_EVIDENCE_EXPORT, scope.collegeId.toString(),
                    "SUCCESS", "count=" + documentIds.size());
            zip.put("httpSuccess", Boolean.TRUE);
            zip.put("documentCount", Integer.valueOf(documentIds.size()));
            return zip;
        } catch (Exception ex) {
            throw new IllegalStateException("CADM07_STORAGE_UNAVAILABLE", ex);
        }
    }

    public Map<String, Object> createRemediation(CollegeScopeGuard.Scope scope, String bodyJson) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.REMEDIATION_CREATE);
        Map<String, Object> body = parseBody(bodyJson);
        String controlRef = required(body, "controlRef");
        String issue = required(body, "issueDescription");
        String controlVersion = stringVal(body.get("controlVersion"));
        UUID evidenceId = parseUuid(stringVal(body.get("evidenceSubmissionId")));
        Instant dueAt = parseInstant(stringVal(body.get("dueAt")), null);
        String ref = "REM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        UUID id = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<UUID>() {
            @Override
            public UUID execute(Connection conn) throws SQLException {
                UUID remId = repo.insertRemediation(conn, scope.tenantId, scope.collegeId, ref, controlRef,
                        controlVersion, evidenceId, issue, scope.userId, dueAt);
                repo.insertRemediationTransition(conn, scope.tenantId, scope.collegeId, remId, null, "OPEN",
                        scope.userId, scope.roleCode, "created");
                UUID auditId = DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_REMEDIATION,
                        remId.toString(), "SUCCESS", "create");
                repo.insertActivity(conn, scope.tenantId, scope.collegeId, scope.userId, scope.roleCode,
                        "REMEDIATION_CREATE", "CADM07", remId.toString(), "SUCCESS", auditId, controlRef);
                return remId;
            }
        });
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("remediationId", id.toString());
        out.put("remediationRef", ref);
        out.put("status", "OPEN");
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> transitionRemediation(CollegeScopeGuard.Scope scope, String remediationIdRaw, String bodyJson) {
        UUID remediationId = UUID.fromString(remediationIdRaw);
        Map<String, Object> body = parseBody(bodyJson);
        String toStatus = required(body, "toStatus").toUpperCase();
        String comment = stringVal(body.get("comment"));
        UUID assignee = parseUuid(stringVal(body.get("assigneeUserId")));
        String resolution = stringVal(body.get("resolutionDetails"));
        if ("ASSIGNED".equals(toStatus) || "IN_PROGRESS".equals(toStatus)) {
            domain.requireDbPermission(scope, Cadm07PermissionMatrix.REMEDIATION_ASSIGN);
        } else if ("CLOSED".equals(toStatus)) {
            domain.requireDbPermission(scope, Cadm07PermissionMatrix.REMEDIATION_CLOSE);
        } else {
            domain.requireDbPermission(scope, Cadm07PermissionMatrix.REMEDIATION_CREATE);
        }
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Map<String, Object> current = repo.getRemediation(conn, scope.tenantId, scope.collegeId, remediationId);
                if (current == null) throw new IllegalArgumentException("Remediation not found");
                String from = String.valueOf(current.get("status"));
                int version = ((Number) current.get("rowVersion")).intValue();
                UUID closedBy = "CLOSED".equals(toStatus) ? scope.userId : null;
                if (!repo.updateRemediationStatus(conn, scope.tenantId, scope.collegeId, remediationId, version,
                        toStatus, assignee, resolution, closedBy)) {
                    throw new IllegalStateException("CADM07_CONCURRENCY:" + MSG_CONCURRENCY);
                }
                repo.insertRemediationTransition(conn, scope.tenantId, scope.collegeId, remediationId, from, toStatus,
                        scope.userId, scope.roleCode, comment);
                DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_REMEDIATION,
                        remediationId.toString(), "SUCCESS", from + "->" + toStatus);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("remediationId", remediationId.toString());
                out.put("status", toStatus);
                out.put("httpSuccess", Boolean.TRUE);
                return out;
            }
        });
    }

    public Map<String, Object> getRemediation(CollegeScopeGuard.Scope scope, String remediationIdRaw) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.VIEW);
        UUID remediationId = UUID.fromString(remediationIdRaw);
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Map<String, Object> rem = repo.getRemediation(conn, scope.tenantId, scope.collegeId, remediationId);
                if (rem == null) throw new IllegalArgumentException("Remediation not found");
                rem.put("history", repo.listRemediationTransitions(conn, scope.tenantId, scope.collegeId, remediationId));
                rem.put("httpSuccess", Boolean.TRUE);
                return rem;
            }
        });
    }

    public Map<String, Object> createNote(CollegeScopeGuard.Scope scope, String bodyJson) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.NOTES_WRITE);
        Map<String, Object> body = parseBody(bodyJson);
        String investigationRef = required(body, "investigationRef");
        String noteBody = required(body, "body");
        String controlRef = stringVal(body.get("controlRef"));
        UUID supersedes = parseUuid(stringVal(body.get("supersedesNoteId")));
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                if (!repo.hasActiveGrant(conn, scope.tenantId, scope.collegeId, scope.userId, "NOTES")
                        && !("R04".equals(scope.roleCode) || "R31".equals(scope.roleCode) || "R10".equals(scope.roleCode))) {
                    throw new Cadm07PermissionDeniedException(Cadm07PermissionMatrix.NOTES_WRITE);
                }
                if (supersedes != null) {
                    Map<String, Object> prior = repo.getNote(conn, scope.tenantId, scope.collegeId, supersedes);
                    if (prior == null) throw new IllegalArgumentException("Prior note not found");
                    if ("IMMUTABLE".equals(String.valueOf(prior.get("status")))) {
                        throw new IllegalStateException("CADM07_NOTE_IMMUTABLE:" + MSG_NOTES_IMMUTABLE);
                    }
                    repo.markNoteImmutable(conn, scope.tenantId, scope.collegeId, supersedes);
                }
                String noteRef = "NOTE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
                UUID noteId = repo.insertNote(conn, scope.tenantId, scope.collegeId, noteRef, investigationRef,
                        controlRef, scope.userId, scope.roleCode, noteBody, supersedes);
                DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_NOTES,
                        noteId.toString(), "SUCCESS", "create");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("noteId", noteId.toString());
                out.put("noteRef", noteRef);
                out.put("status", "OPEN");
                out.put("httpSuccess", Boolean.TRUE);
                return out;
            }
        });
    }

    public Map<String, Object> listNotes(CollegeScopeGuard.Scope scope, Map<String, String> filters) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.NOTES_READ);
        Map<String, String> paging = domain.normalizePagingFilters(filters);
        int page = Integer.parseInt(paging.get("page"));
        int pageSize = Integer.parseInt(paging.get("pageSize"));
        String investigationRef = blank(filters.get("investigationRef"));
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        List<Map<String, Object>> items = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> execute(Connection conn) throws SQLException {
                return repo.listNotes(conn, scope.tenantId, scope.collegeId, investigationRef, pageSize, (page - 1) * pageSize);
            }
        });
        Map<String, Object> out = basePage(scope, page, pageSize);
        out.put("items", items);
        out.put("totalItems", Integer.valueOf(items.size()));
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> grantAuthority(CollegeScopeGuard.Scope scope, String bodyJson) {
        domain.requireDbPermission(scope, Cadm07PermissionMatrix.AUTHORITY_MANAGE);
        Map<String, Object> body = parseBody(bodyJson);
        UUID grantee = UUID.fromString(required(body, "granteeUserId"));
        String purpose = required(body, "purpose").toUpperCase();
        UUID departmentId = parseUuid(stringVal(body.get("departmentId")));
        String investigationRef = stringVal(body.get("investigationRef"));
        if (db == null) throw new IllegalStateException("CADM07_DB_UNAVAILABLE");
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        UUID grantId = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<UUID>() {
            @Override
            public UUID execute(Connection conn) throws SQLException {
                String sql = "INSERT INTO cadm07.authority_grant "
                        + "(tenant_id, college_id, grantee_user_id, purpose, department_id, investigation_ref, created_by) "
                        + "VALUES (?,?,?,?,?,?,?) RETURNING id";
                try (java.sql.PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, scope.tenantId);
                    ps.setObject(2, scope.collegeId);
                    ps.setObject(3, grantee);
                    ps.setString(4, purpose);
                    ps.setObject(5, departmentId);
                    ps.setString(6, investigationRef);
                    ps.setObject(7, scope.userId);
                    try (java.sql.ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject(1);
                        DurableAuditWriter.append(conn, ctx, scope.tenantId, DurableAuditWriter.ACTION_AUTHORITY,
                                id.toString(), "SUCCESS", "purpose=" + purpose);
                        return id;
                    }
                }
            }
        });
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("grantId", grantId.toString());
        out.put("purpose", purpose);
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    private UUID resolveTrustedDepartment(CollegeScopeGuard.Scope scope) {
        try {
            String base = System.getProperty("campx.cadm04.baseUrl",
                    System.getenv("CAMPX_CADM04_BASE_URL") == null ? "http://127.0.0.1:8110"
                            : System.getenv("CAMPX_CADM04_BASE_URL"));
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                    new java.net.URL(base + "/api/v1/cadm/04/hod-department-scope").openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("X-User-Id", scope.userId.toString());
            conn.setRequestProperty("X-Tenant-Id", scope.tenantId.toString());
            conn.setRequestProperty("X-College-Id", scope.collegeId.toString());
            conn.setRequestProperty("X-User-Role", scope.roleCode);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(10000);
            int status = conn.getResponseCode();
            if (status >= 400) return null;
            java.io.InputStream in = conn.getInputStream();
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
            Map<String, Object> parsed = SimpleJsonParser.parseObject(new String(out.toByteArray(), "UTF-8"));
            Object depts = parsed.get("departmentIds");
            if (depts instanceof List && !((List<?>) depts).isEmpty()) {
                return UUID.fromString(String.valueOf(((List<?>) depts).get(0)));
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private boolean canHistoryAll(CollegeScopeGuard.Scope scope) {
        return "R04".equals(scope.roleCode) || "R31".equals(scope.roleCode)
                || Cadm07PermissionMatrix.allows(scope.roleCode, Cadm07PermissionMatrix.HISTORY_VIEW_ALL);
    }

    private boolean canHistoryOwn(CollegeScopeGuard.Scope scope) {
        if ("R05".equals(scope.roleCode)) return false;
        return "R10".equals(scope.roleCode) || "R08".equals(scope.roleCode)
                || Cadm07PermissionMatrix.allows(scope.roleCode, Cadm07PermissionMatrix.HISTORY_VIEW_OWN);
    }

    private static Map<String, Object> basePage(CollegeScopeGuard.Scope scope, int page, int pageSize) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("roleCode", scope.roleCode);
        out.put("page", Integer.valueOf(page));
        out.put("pageSize", Integer.valueOf(pageSize));
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    private static Map<String, Object> parseBody(String bodyJson) {
        if (bodyJson == null || bodyJson.trim().isEmpty()) {
            return new LinkedHashMap<String, Object>();
        }
        return SimpleJsonParser.parseObject(bodyJson);
    }

    private static String required(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null || String.valueOf(v).trim().isEmpty()) {
            throw new IllegalArgumentException(key + " is required");
        }
        return String.valueOf(v).trim();
    }

    private static String stringVal(Object v) {
        return v == null ? null : String.valueOf(v).trim();
    }

    private static String blank(String v) {
        return v == null || v.trim().isEmpty() ? null : v.trim();
    }

    private static long longVal(Object v, long defaultVal) {
        if (v instanceof Number) return ((Number) v).longValue();
        if (v == null) return defaultVal;
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }

    private static long decodedBase64Length(String contentBase64) {
        if (contentBase64 == null) {
            return 0L;
        }
        String cleaned = contentBase64.replaceAll("\\s", "");
        if (cleaned.isEmpty()) {
            return 0L;
        }
        try {
            return java.util.Base64.getDecoder().decode(cleaned).length;
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("contentBase64 is not valid Base64");
        }
    }

    private static Instant parseInstant(String raw, Instant defaultVal) {
        if (raw == null || raw.trim().isEmpty()) return defaultVal;
        try {
            return Instant.parse(raw.trim());
        } catch (Exception e) {
            return defaultVal;
        }
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
