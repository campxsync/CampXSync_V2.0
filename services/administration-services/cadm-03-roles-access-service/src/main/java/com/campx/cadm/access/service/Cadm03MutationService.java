package com.campx.cadm.access.service;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.access.audit.DurableAuditWriter;
import com.campx.cadm.access.config.DatabaseConnectionManager;
import com.campx.cadm.access.repository.PostgresCadm03Repository;
import com.campx.cadm.access.security.Cadm03PermissionMatrix;
import com.campx.cadm.access.security.CollegeScopeGuard;
import com.campx.cadm.access.security.UserSecurityContext;
import com.campx.cadm.access.util.Cadm03JsonBody;
import com.campx.cadm.access.workflow.Cadm03RequestGuards;
import com.campx.cadm.access.workflow.Cadm03WorkflowException;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class Cadm03MutationService {

  public static final String ACTION_SUBMIT = "CADM03_REQUEST_SUBMIT";
  public static final String ACTION_CANCEL = "CADM03_REQUEST_CANCEL";
  public static final String ACTION_APPROVE = "CADM03_REQUEST_APPROVE";
  public static final String ACTION_REJECT = "CADM03_REQUEST_REJECT";
  public static final String ACTION_APPLY = "CADM03_ASSIGN_APPLY";
  public static final String ACTION_REVOKE = "CADM03_ASSIGN_REVOKE";

  private final DatabaseConnectionManager db;
  private final PostgresCadm03Repository repository;

  public Cadm03MutationService() {
    this(DatabaseConnectionManager.getInstance(), new PostgresCadm03Repository());
  }

  public Cadm03MutationService(DatabaseConnectionManager db, PostgresCadm03Repository repository) {
    this.db = db;
    this.repository = repository == null ? new PostgresCadm03Repository() : repository;
  }

  public Map<String, Object> submit(CollegeScopeGuard.Scope scope, byte[] bodyBytes, String traceId) {
    Map<String, String> fields = Cadm03JsonBody.parseStrings(bodyBytes);
    UUID subject = Cadm03JsonBody.parseUuid(fields, "subjectUserId");
    String roleCode = fields.get("roleCode");
    String reason = fields.get("reason");
    String idempotencyKey = fields.get("idempotencyKey");
    UUID departmentId = Cadm03JsonBody.parseUuid(fields, "departmentId");
    Boolean approvalRequired = Cadm03JsonBody.parseBoolean(bodyBytes, "approvalRequired");

    if (subject == null || roleCode == null || roleCode.trim().isEmpty()) {
      throw new Cadm03WorkflowException("CADM03_BAD_REQUEST", "subjectUserId and roleCode are required.", 400);
    }

    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
      @Override
      public Map<String, Object> execute(Connection conn) throws SQLException {
        ctx.requirePermission(conn, Cadm03PermissionMatrix.REQUEST_SUBMIT);
        if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
          UUID existing = repository.findByIdempotencyKey(conn, idempotencyKey);
          if (existing != null) {
            Map<String, Object> out = new LinkedHashMap<String, Object>();
            out.put("id", existing.toString());
            out.put("idempotentReplay", Boolean.TRUE);
            return out;
          }
        }
        if (!repository.isSubjectInCollege(conn, scope.tenantId, scope.collegeId, subject)) {
          auditDeny(conn, ctx, scope.tenantId, "CADM03_SCOPE_VIOLATION",
              "Subject is not in this college.", traceId);
          throw new Cadm03WorkflowException("CADM03_SCOPE_VIOLATION",
              "That person is not in your college.", 409);
        }
        boolean open = repository.hasOpenRequest(conn, scope.tenantId, scope.collegeId, subject, roleCode);
        Cadm03RequestGuards.Refusal refusal = Cadm03RequestGuards.checkSubmit(
            scope.userId, subject, null, roleCode, open);
        if (refusal != null) {
          auditDeny(conn, ctx, scope.tenantId, refusal.code, refusal.message, traceId);
          throw new Cadm03WorkflowException(refusal.code, refusal.message, 409);
        }
        UUID auditId = auditOk(conn, ctx, scope.tenantId, ACTION_SUBMIT, "submit", traceId, "subject,role");

        boolean needsApproval = approvalRequired != null && approvalRequired.booleanValue();
        UUID requestId = repository.insertRequest(conn, scope.tenantId, scope.collegeId, scope.userId,
            subject, roleCode, departmentId, departmentId == null ? "COLLEGE" : "DEPARTMENT",
            reason, needsApproval, idempotencyKey);

        repository.transitionStatus(conn, requestId, "SUBMITTED", "VALIDATED", scope.userId, "validated", auditId);
        String status = "VALIDATED";
        if (needsApproval) {
          repository.transitionStatus(conn, requestId, "VALIDATED", "AWAITING_APPROVAL", scope.userId,
              "awaiting approval", auditId);
          status = "AWAITING_APPROVAL";
        } else {
          repository.transitionStatus(conn, requestId, "VALIDATED", "APPROVED", scope.userId,
              "auto-approved", auditId);
          status = "APPROVED";
          status = autoApplyIfAllowed(conn, ctx, scope, requestId, auditId, status);
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("id", requestId.toString());
        out.put("status", status);
        out.put("auditEventId", auditId == null ? null : auditId.toString());
        return out;
      }
    });
  }

  public Map<String, Object> cancel(CollegeScopeGuard.Scope scope, UUID requestId, String traceId) {
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return ctx.executeInTransaction(db, conn -> {
      ctx.requirePermission(conn, Cadm03PermissionMatrix.REQUEST_SUBMIT);
      Map<String, Object> row = repository.loadRequest(conn, scope.collegeId, requestId);
      if (row == null) throw notFound();
      UUID requester = UUID.fromString(String.valueOf(row.get("requesterUserId")));
      if (!scope.userId.equals(requester)) {
        auditDeny(conn, ctx, scope.tenantId, "CADM03_FORBIDDEN", "Only the requester can cancel.", traceId);
        throw new Cadm03WorkflowException("CADM03_FORBIDDEN", "Only the requester can cancel this request.", 403);
      }
      String status = String.valueOf(row.get("status"));
      if (!Cadm03RequestGuards.isOpenStatus(status) || "ACTIVE".equals(status)) {
        throw new Cadm03WorkflowException("CADM03_BAD_STATE", "This request cannot be cancelled.", 409);
      }
      UUID auditId = auditOk(conn, ctx, scope.tenantId, ACTION_CANCEL, "cancel", traceId, "requestId");
      repository.transitionStatus(conn, requestId, status, "CANCELLED", scope.userId, "cancelled", auditId);
      return envelope(requestId, "CANCELLED", auditId);
    });
  }

  public Map<String, Object> approve(CollegeScopeGuard.Scope scope, UUID requestId, byte[] bodyBytes, String traceId) {
    Map<String, String> fields = Cadm03JsonBody.parseStrings(bodyBytes);
    String reason = fields.get("reason");
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return ctx.executeInTransaction(db, conn -> {
      ctx.requirePermission(conn, Cadm03PermissionMatrix.REQUEST_APPROVE);
      Map<String, Object> row = repository.loadRequest(conn, scope.collegeId, requestId);
      if (row == null) throw notFound();
      UUID requester = UUID.fromString(String.valueOf(row.get("requesterUserId")));
      UUID subject = UUID.fromString(String.valueOf(row.get("subjectUserId")));
      Cadm03RequestGuards.Refusal sod = Cadm03RequestGuards.checkApprove(scope.userId, requester, subject);
      if (sod != null) {
        auditDeny(conn, ctx, scope.tenantId, sod.code, sod.message, traceId);
        throw new Cadm03WorkflowException(sod.code, sod.message, 409);
      }
      String status = String.valueOf(row.get("status"));
      if (!"AWAITING_APPROVAL".equals(status)) {
        throw new Cadm03WorkflowException("CADM03_BAD_STATE", "Request is not awaiting approval.", 409);
      }
      UUID auditId = auditOk(conn, ctx, scope.tenantId, ACTION_APPROVE, "approve", traceId, "requestId");
      repository.insertDecision(conn, scope.tenantId, scope.collegeId, requestId,
          scope.userId, "APPROVED", reason, auditId);
      repository.transitionStatus(conn, requestId, "AWAITING_APPROVAL", "APPROVED", scope.userId, reason, auditId);
      String next = autoApplyIfAllowed(conn, ctx, scope, requestId, auditId, "APPROVED");
      return envelope(requestId, next, auditId);
    });
  }

  public Map<String, Object> reject(CollegeScopeGuard.Scope scope, UUID requestId, byte[] bodyBytes, String traceId) {
    Map<String, String> fields = Cadm03JsonBody.parseStrings(bodyBytes);
    String reason = fields.get("reason");
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return ctx.executeInTransaction(db, conn -> {
      ctx.requirePermission(conn, Cadm03PermissionMatrix.REQUEST_APPROVE);
      Map<String, Object> row = repository.loadRequest(conn, scope.collegeId, requestId);
      if (row == null) throw notFound();
      String status = String.valueOf(row.get("status"));
      if (!"AWAITING_APPROVAL".equals(status)) {
        throw new Cadm03WorkflowException("CADM03_BAD_STATE", "Request is not awaiting approval.", 409);
      }
      UUID auditId = auditOk(conn, ctx, scope.tenantId, ACTION_REJECT, "reject", traceId, "requestId");
      repository.insertDecision(conn, scope.tenantId, scope.collegeId, requestId,
          scope.userId, "REJECTED", reason, auditId);
      repository.transitionStatus(conn, requestId, "AWAITING_APPROVAL", "REJECTED", scope.userId, reason, auditId);
      return envelope(requestId, "REJECTED", auditId);
    });
  }

  public Map<String, Object> apply(CollegeScopeGuard.Scope scope, UUID requestId, String traceId) {
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return ctx.executeInTransaction(db, conn -> {
      ctx.requirePermission(conn, Cadm03PermissionMatrix.ASSIGN_APPLY);
      if (FirstReleaseAllowlist.isAllowlistEmpty()) {
        auditDeny(conn, ctx, scope.tenantId, Cadm03RequestGuards.ALLOWLIST_EMPTY,
            "Allowlist empty.", traceId);
        throw new Cadm03WorkflowException(Cadm03RequestGuards.ALLOWLIST_EMPTY,
            "No roles are assignable until the release allowlist is configured.", 503);
      }
      Map<String, Object> row = repository.loadRequest(conn, scope.collegeId, requestId);
      if (row == null) throw notFound();
      String status = String.valueOf(row.get("status"));
      if (!"APPROVED".equals(status)) {
        throw new Cadm03WorkflowException("CADM03_BAD_STATE", "Request must be approved before apply.", 409);
      }
      UUID auditId = auditOk(conn, ctx, scope.tenantId, ACTION_APPLY, "apply", traceId, "requestId");
      String next = applyInternal(conn, ctx, scope, row, requestId, auditId);
      return envelope(requestId, next, auditId);
    });
  }

  public Map<String, Object> revoke(CollegeScopeGuard.Scope scope, UUID requestId, String traceId) {
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return ctx.executeInTransaction(db, conn -> {
      ctx.requirePermission(conn, Cadm03PermissionMatrix.ASSIGN_REVOKE);
      Map<String, Object> row = repository.loadRequest(conn, scope.collegeId, requestId);
      if (row == null) throw notFound();
      if (!"ACTIVE".equals(String.valueOf(row.get("status")))) {
        throw new Cadm03WorkflowException("CADM03_BAD_STATE", "Only active assignments can be revoked.", 409);
      }
      String roleCode = String.valueOf(row.get("roleCode"));
      int admins = repository.countActiveCollegeAdmins(conn, scope.tenantId, scope.collegeId);
      Cadm03RequestGuards.Refusal last = Cadm03RequestGuards.checkRevokeCollegeAdmin(roleCode, admins);
      if (last != null) {
        auditDeny(conn, ctx, scope.tenantId, last.code, last.message, traceId);
        throw new Cadm03WorkflowException(last.code, last.message, 409);
      }
      UUID auditId = auditOk(conn, ctx, scope.tenantId, ACTION_REVOKE, "revoke", traceId, "requestId");
      Object iamRef = row.get("iamAssignmentId");
      if (iamRef != null && !String.valueOf(iamRef).isEmpty()) {
        try {
          repository.callRevokeRole(conn, UUID.fromString(String.valueOf(iamRef)),
              scope.tenantId, scope.collegeId);
        } catch (SQLException ex) {
          repository.transitionStatus(conn, requestId, "ACTIVE", "UNCONFIRMED", scope.userId,
              ex.getMessage(), auditId);
          throw new Cadm03WorkflowException("CADM03_UNCONFIRMED",
              "Revoke could not be confirmed against shared IAM.", 503);
        }
      }
      repository.transitionStatus(conn, requestId, "ACTIVE", "REVOKED", scope.userId, "revoked", auditId);
      return envelope(requestId, "REVOKED", auditId);
    });
  }

  private String autoApplyIfAllowed(Connection conn, UserSecurityContext ctx, CollegeScopeGuard.Scope scope,
                                    UUID requestId, UUID auditId, String currentStatus) throws SQLException {
    if (!ctx.hasPermission(conn, Cadm03PermissionMatrix.ASSIGN_APPLY)) {
      return currentStatus;
    }
    Map<String, Object> row = repository.loadRequest(conn, scope.collegeId, requestId);
    if (row == null) return currentStatus;
    if (!"APPROVED".equals(String.valueOf(row.get("status")))) return currentStatus;
    return applyInternal(conn, ctx, scope, row, requestId, auditId);
  }

  private String applyInternal(Connection conn, UserSecurityContext ctx, CollegeScopeGuard.Scope scope,
                               Map<String, Object> row, UUID requestId, UUID auditId) throws SQLException {
    repository.transitionStatus(conn, requestId, "APPROVED", "APPLYING", scope.userId, "applying", auditId);
    UUID subject = UUID.fromString(String.valueOf(row.get("subjectUserId")));
    String roleCode = String.valueOf(row.get("roleCode"));
    UUID dept = null;
    Object deptObj = row.get("departmentId");
    if (deptObj != null && !String.valueOf(deptObj).isEmpty()) {
      dept = UUID.fromString(String.valueOf(deptObj));
    }
    try {
      UUID iamId = repository.callAssignRole(conn, subject, roleCode, scope.tenantId, scope.collegeId,
          dept, new Timestamp(System.currentTimeMillis()), null, requestId.toString());
      repository.setIamAssignmentId(conn, requestId, iamId);
      repository.transitionStatus(conn, requestId, "APPLYING", "ACTIVE", scope.userId,
          "Assigned — takes effect at next sign-in/refresh", auditId);
      return "ACTIVE";
    } catch (SQLException ex) {
      repository.transitionStatus(conn, requestId, "APPLYING", "UNCONFIRMED", scope.userId,
          "apply failed", auditId);
      throw new Cadm03WorkflowException("CADM03_UNCONFIRMED",
          "Assignment could not be confirmed against shared IAM.", 503);
    }
  }

  private UUID auditOk(Connection conn, UserSecurityContext ctx, UUID tenantId,
                       String action, String phase, String traceId, String fields) throws SQLException {
    try {
      return DurableAuditWriter.append(conn, ctx, tenantId, action, traceId, phase, traceId, fields, "SUCCESS");
    } catch (DurableAuditWriter.AuditUnavailableException | DurableAuditWriter.AuditUnconfirmedException ex) {
      throw new Cadm03WorkflowException("CADM03_AUDIT_UNAVAILABLE",
          "This action could not be recorded in the audit log.", 503);
    }
  }

  private void auditDeny(Connection conn, UserSecurityContext ctx, UUID tenantId,
                         String code, String message, String traceId) throws SQLException {
    try {
      DurableAuditWriter.writeBlocked(conn, ctx, tenantId, traceId, code, message);
    } catch (DurableAuditWriter.AuditUnavailableException | DurableAuditWriter.AuditUnconfirmedException ex) {
      throw new Cadm03WorkflowException("CADM03_AUDIT_UNAVAILABLE",
          "This action could not be recorded in the audit log.", 503);
    }
  }

  private static Cadm03WorkflowException notFound() {
    return new Cadm03WorkflowException("CADM03_NOT_FOUND", "That request was not found in this college.", 404);
  }

  private static Map<String, Object> envelope(UUID id, String status, UUID auditId) {
    Map<String, Object> out = new LinkedHashMap<String, Object>();
    out.put("id", id.toString());
    out.put("status", status);
    out.put("auditEventId", auditId == null ? null : auditId.toString());
    return out;
  }
}