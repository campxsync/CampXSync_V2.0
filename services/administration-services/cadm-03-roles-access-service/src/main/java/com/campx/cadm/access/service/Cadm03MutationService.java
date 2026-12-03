package com.campx.cadm.access.service;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.access.audit.DurableAuditWriter;
import com.campx.cadm.access.config.DatabaseConnectionManager;
import com.campx.cadm.access.repository.PostgresCadm03Repository;
import com.campx.cadm.access.security.Cadm03PermissionMatrix;
import com.campx.cadm.access.security.Cadm03SafeErrors;
import com.campx.cadm.access.security.CollegeScopeGuard;
import com.campx.cadm.access.security.UserSecurityContext;
import com.campx.cadm.access.util.Cadm03JsonBody;
import com.campx.cadm.access.workflow.Cadm03DelegationGuards;
import com.campx.cadm.access.workflow.Cadm03RequestGuards;
import com.campx.cadm.access.workflow.Cadm03WorkflowException;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Cadm03MutationService {

  public static final String ACTION_SUBMIT = "CADM03_REQUEST_SUBMIT";
  public static final String ACTION_CANCEL = "CADM03_REQUEST_CANCEL";
  public static final String ACTION_APPROVE = "CADM03_REQUEST_APPROVE";
  public static final String ACTION_REJECT = "CADM03_REQUEST_REJECT";
  public static final String ACTION_APPLY = "CADM03_ASSIGN_APPLY";
  public static final String ACTION_REVOKE = "CADM03_ASSIGN_REVOKE";
  public static final String ACTION_DELEGATION_ISSUE = "CADM03_DELEGATION_ISSUE";
  public static final String ACTION_DELEGATION_REVOKE = "CADM03_DELEGATION_REVOKE";
  public static final String ACTION_CONFLICT = "CADM03_STATUS_CONFLICT";
  private static final int REJECT_REASON_MIN = 3;
  private static final int REJECT_REASON_MAX = 500;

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
    Timestamp validFrom = parseValidityTimestamp(fields.get("validFrom"), "validFrom");
    Timestamp validTo = parseValidityTimestamp(fields.get("validTo"), "validTo");
    if (validFrom != null && validTo != null && validTo.before(validFrom)) {
      throw new Cadm03WorkflowException("CADM03_BAD_REQUEST", "validTo must not be before validFrom.", 400);
    }

    if (subject == null || roleCode == null || roleCode.trim().isEmpty()) {
      throw new Cadm03WorkflowException("CADM03_BAD_REQUEST", "subjectUserId and roleCode are required.", 400);
    }

    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return executeMutationTx(scope, ctx, traceId, "submit", new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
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
        UUID delegationId = null;
        if (CollegeScopeGuard.isRegistrar(scope.role)) {
          Map<String, Object> delegation = repository.findActiveDelegationForDelegate(
              conn, scope.tenantId, scope.collegeId, scope.userId);
          Cadm03DelegationGuards.Refusal dRef = Cadm03DelegationGuards.checkRegistrarAuthority(
              delegation, roleCode, System.currentTimeMillis());
          if (dRef != null) {
            auditDeny(conn, ctx, scope.tenantId, dRef.code, dRef.message, traceId);
            throw new Cadm03WorkflowException(dRef.code, dRef.message, 409);
          }
          delegationId = UUID.fromString(String.valueOf(delegation.get("id")));
        }
        boolean open = repository.hasOpenRequest(conn, scope.tenantId, scope.collegeId, subject, roleCode);
        Cadm03RequestGuards.Refusal refusal = Cadm03RequestGuards.checkSubmit(
            scope.userId, subject, null, roleCode, open);
        if (refusal != null) {
          auditDeny(conn, ctx, scope.tenantId, refusal.code, refusal.message, traceId);
          throw new Cadm03WorkflowException(refusal.code, refusal.message, 409);
        }
        UUID auditId = auditOk(conn, ctx, scope.tenantId, ACTION_SUBMIT, "submit", traceId,
            "subject,role,validFrom,validTo");

        boolean needsApproval = approvalRequired != null && approvalRequired.booleanValue();
        boolean targetActive = repository.isSubjectSignInActive(conn, scope.tenantId, scope.collegeId, subject);
        UUID requestId = repository.insertRequest(conn, scope.tenantId, scope.collegeId, scope.userId,
            subject, roleCode, departmentId, departmentId == null ? "COLLEGE" : "DEPARTMENT",
            reason, needsApproval, idempotencyKey, delegationId, validFrom, validTo);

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
        out.put("subjectUserId", subject.toString());
        out.put("targetAccountActive", Boolean.valueOf(targetActive));
        out.put("auditEventId", auditId == null ? null : auditId.toString());
        return out;
      }
    });
  }

  public Map<String, Object> cancel(CollegeScopeGuard.Scope scope, UUID requestId, String traceId) {
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return executeMutationTx(scope, ctx, traceId, String.valueOf(requestId), conn -> {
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
      return envelope(requestId, "CANCELLED", auditId, parseUuidField(row.get("subjectUserId")));
    });
  }

  public Map<String, Object> approve(CollegeScopeGuard.Scope scope, UUID requestId, byte[] bodyBytes, String traceId) {
    Map<String, String> fields = Cadm03JsonBody.parseStrings(bodyBytes);
    String reason = fields.get("reason");
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return executeMutationTx(scope, ctx, traceId, String.valueOf(requestId), conn -> {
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
      return envelope(requestId, next, auditId, subject);
    });
  }

  public Map<String, Object> reject(CollegeScopeGuard.Scope scope, UUID requestId, byte[] bodyBytes, String traceId) {
    Map<String, String> fields = Cadm03JsonBody.parseStrings(bodyBytes);
    String reason = validateRejectReason(fields.get("reason"));
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return executeMutationTx(scope, ctx, traceId, String.valueOf(requestId), conn -> {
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
      return envelope(requestId, "REJECTED", auditId, parseUuidField(row.get("subjectUserId")));
    });
  }

  public Map<String, Object> apply(CollegeScopeGuard.Scope scope, UUID requestId, String traceId) {
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return executeMutationTx(scope, ctx, traceId, String.valueOf(requestId), conn -> {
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
      return envelope(requestId, next, auditId, parseUuidField(row.get("subjectUserId")));
    });
  }

  public Map<String, Object> revoke(CollegeScopeGuard.Scope scope, UUID requestId, String traceId) {
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return executeMutationTx(scope, ctx, traceId, String.valueOf(requestId), conn -> {
      ctx.requirePermission(conn, Cadm03PermissionMatrix.ASSIGN_REVOKE);
      Map<String, Object> row = repository.loadRequest(conn, scope.collegeId, requestId);
      if (row == null) throw notFound();
      if (!"ACTIVE".equals(String.valueOf(row.get("status")))) {
        throw new Cadm03WorkflowException("CADM03_BAD_STATE", "Only active assignments can be revoked.", 409);
      }
      if (CollegeScopeGuard.isRegistrar(scope.role)) {
        UUID delOnRequest = parseUuidField(row.get("delegationId"));
        UUID requester = UUID.fromString(String.valueOf(row.get("requesterUserId")));
        UUID delegationDelegate = null;
        if (delOnRequest != null) {
          Map<String, Object> del = repository.loadDelegation(conn, scope.collegeId, delOnRequest);
          if (del != null && del.get("delegateUserId") != null) {
            delegationDelegate = UUID.fromString(String.valueOf(del.get("delegateUserId")));
          }
        }
        Cadm03DelegationGuards.Refusal scopeRef = Cadm03DelegationGuards.checkRegistrarRevokeAssignment(
            scope.userId, requester, delOnRequest, delegationDelegate);
        if (scopeRef != null) {
          auditDeny(conn, ctx, scope.tenantId, scopeRef.code, scopeRef.message, traceId);
          throw new Cadm03WorkflowException(scopeRef.code, scopeRef.message, 403);
        }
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
      return envelope(requestId, "REVOKED", auditId, parseUuidField(row.get("subjectUserId")));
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
    UUID subject = UUID.fromString(String.valueOf(row.get("subjectUserId")));
    String roleCode = String.valueOf(row.get("roleCode"));
    if (CollegeScopeGuard.isRegistrar(scope.role)) {
      UUID delOnRequest = parseUuidField(row.get("delegationId"));
      Map<String, Object> delegation = delOnRequest == null
          ? null
          : repository.loadDelegation(conn, scope.collegeId, delOnRequest);
      Cadm03DelegationGuards.Refusal dRef = Cadm03DelegationGuards.checkRegistrarAuthority(
          delegation, roleCode, System.currentTimeMillis());
      if (dRef != null) {
        auditDeny(conn, ctx, scope.tenantId, dRef.code, dRef.message, String.valueOf(requestId));
        throw new Cadm03WorkflowException(dRef.code, dRef.message, 409);
      }
    }
    repository.transitionStatus(conn, requestId, "APPROVED", "APPLYING", scope.userId, "applying", auditId);
    UUID dept = null;
    Object deptObj = row.get("departmentId");
    if (deptObj != null && !String.valueOf(deptObj).isEmpty()) {
      dept = UUID.fromString(String.valueOf(deptObj));
    }
    try {
      Timestamp rowValidFrom = parseStoredTimestamp(row.get("validFrom"));
      if (rowValidFrom == null) rowValidFrom = new Timestamp(System.currentTimeMillis());
      Timestamp rowValidTo = parseStoredTimestamp(row.get("validTo"));
      UUID iamId = repository.callAssignRole(conn, subject, roleCode, scope.tenantId, scope.collegeId,
          dept, rowValidFrom, rowValidTo, requestId.toString());
      repository.setIamAssignmentId(conn, requestId, iamId);
      boolean targetActive = repository.isSubjectSignInActive(conn, scope.tenantId, scope.collegeId, subject);
      String activeNote = targetActive
          ? "Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds."
          : "Role assignment recorded — waits for account activation";
      repository.transitionStatus(conn, requestId, "APPLYING", "ACTIVE", scope.userId, activeNote, auditId);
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
    return envelope(id, status, auditId, null);
  }

  private static Map<String, Object> envelope(UUID id, String status, UUID auditId, UUID subjectUserId) {
    Map<String, Object> out = new LinkedHashMap<String, Object>();
    out.put("id", id.toString());
    out.put("status", status);
    if (subjectUserId != null) {
      out.put("subjectUserId", subjectUserId.toString());
    }
    out.put("auditEventId", auditId == null ? null : auditId.toString());
    return out;
  }

  private static Timestamp parseValidityTimestamp(String raw, String field) {
    if (raw == null || raw.trim().isEmpty()) return null;
    String s = raw.trim();
    try {
      if (s.length() == 10 && s.charAt(4) == '-' && s.charAt(7) == '-') {
        return Timestamp.from(LocalDate.parse(s).atStartOfDay(ZoneOffset.UTC).toInstant());
      }
      return Timestamp.from(Instant.parse(s));
    } catch (Exception ex) {
      throw new Cadm03WorkflowException("CADM03_BAD_REQUEST", "Invalid " + field + " date/timestamp.", 400);
    }
  }

  private static Timestamp parseStoredTimestamp(Object raw) {
    if (raw == null) return null;
    String s = String.valueOf(raw).trim();
    if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
    try {
      if (s.length() >= 10 && s.charAt(4) == '-' && s.charAt(7) == '-') {
        if (s.length() == 10) {
          return Timestamp.from(LocalDate.parse(s).atStartOfDay(ZoneOffset.UTC).toInstant());
        }
        String normalized = s.replace(' ', 'T');
        if (!normalized.endsWith("Z") && !normalized.contains("+") && normalized.length() >= 19) {
          return Timestamp.from(LocalDate.parse(s.substring(0, 10)).atStartOfDay(ZoneOffset.UTC).toInstant());
        }
        return Timestamp.from(Instant.parse(normalized));
      }
    } catch (Exception ignored) {
    }
    return null;
  }

  public static String validateRejectReason(String raw) {
    String trimmed = raw == null ? "" : raw.trim();
    if (trimmed.length() < REJECT_REASON_MIN || trimmed.length() > REJECT_REASON_MAX) {
      throw new Cadm03WorkflowException("CADM03_BAD_REQUEST",
          "A rejection reason between 3 and 500 characters is required.", 400);
    }
    if (Cadm03SafeErrors.looksUnsafeForClient(trimmed)) {
      throw new Cadm03WorkflowException("CADM03_BAD_REQUEST",
          "Rejection reason must not contain tokens, passwords, or internal details.", 400);
    }
    return trimmed;
  }

  private <T> T executeMutationTx(CollegeScopeGuard.Scope scope, UserSecurityContext ctx, String traceId,
                                  String entityRef, UserSecurityContext.TransactionCallback<T> work) {
    try {
      return ctx.executeInTransaction(db, work);
    } catch (RuntimeException ex) {
      if (isStatusConflict(ex)) {
        try {
          ctx.executeInTransaction(db, conn -> {
            DurableAuditWriter.append(conn, ctx, scope.tenantId, ACTION_CONFLICT, entityRef,
                "conflict", traceId, "status,row_version", "DENIED");
            return Boolean.TRUE;
          });
        } catch (RuntimeException ignored) {
          // Safe fallback: conflict HTTP 409 still returned even if secondary audit tx fails.
        }
        throw new Cadm03WorkflowException("CADM03_STATUS_CONFLICT",
            "This request or assignment was updated concurrently. Reload and try again.", 409);
      }
      throw ex;
    }
  }

  public static boolean isStatusConflict(Throwable ex) {
    Throwable cur = ex;
    while (cur != null) {
      String msg = cur.getMessage();
      if (msg != null && (msg.contains("CADM03_STATUS_CONFLICT") || msg.contains("CADM03_DELEGATION_STATUS_CONFLICT"))) {
        return true;
      }
      if (cur instanceof SQLException) {
        String state = ((SQLException) cur).getSQLState();
        if ("40001".equals(state) || "40P01".equals(state)) {
          return true;
        }
      }
      cur = cur.getCause();
    }
    return false;
  }

  public Map<String, Object> issueDelegation(CollegeScopeGuard.Scope scope, byte[] bodyBytes, String traceId) {
    List<String> roleSubset = Cadm03DelegationGuards.normalizeRoleList(
        Cadm03JsonBody.parseStringArray(bodyBytes, "roleSubset"));
    Map<String, String> fields = Cadm03JsonBody.parseStrings(bodyBytes);
    UUID delegateUserId = Cadm03JsonBody.parseUuid(fields, "delegateUserId");
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return ctx.executeInTransaction(db, conn -> {
      boolean mayDelegate = ctx.hasPermission(conn, Cadm03PermissionMatrix.DELEGATE_MANAGE);
      Cadm03DelegationGuards.Refusal noRe = Cadm03DelegationGuards.checkNoRedelegate(mayDelegate);
      if (noRe != null) {
        auditDeny(conn, ctx, scope.tenantId, noRe.code, noRe.message, traceId);
        throw new Cadm03WorkflowException(noRe.code, noRe.message, 403);
      }
      ctx.requirePermission(conn, Cadm03PermissionMatrix.DELEGATE_MANAGE);
      if (delegateUserId == null) {
        throw new Cadm03WorkflowException("CADM03_BAD_REQUEST", "delegateUserId is required.", 400);
      }
      if (scope.userId.equals(delegateUserId)) {
        throw new Cadm03WorkflowException(Cadm03DelegationGuards.DELEGATION_SUBSET_INVALID,
            "You cannot delegate assignment authority to yourself.", 409);
      }
      if (!repository.isSubjectInCollege(conn, scope.tenantId, scope.collegeId, delegateUserId)) {
        throw new Cadm03WorkflowException("CADM03_SCOPE_VIOLATION",
            "The delegate must belong to your college.", 409);
      }
      Cadm03DelegationGuards.Refusal subset = Cadm03DelegationGuards.checkIssueRoleSubset(roleSubset);
      if (subset != null) {
        auditDeny(conn, ctx, scope.tenantId, subset.code, subset.message, traceId);
        throw new Cadm03WorkflowException(subset.code, subset.message, 409);
      }
      if (repository.hasActiveDelegationForDelegate(conn, scope.tenantId, scope.collegeId, delegateUserId)) {
        throw new Cadm03WorkflowException("CADM03_DELEGATION_ACTIVE_EXISTS",
            "An active delegation already exists for this Registrar.", 409);
      }
      long now = System.currentTimeMillis();
      Timestamp validFrom = new Timestamp(now);
      Timestamp validTo = new Timestamp(now + Cadm03DelegationGuards.FIXED_VALIDITY_DAYS * 24L * 60L * 60L * 1000L);
      String subsetJson = toJsonArray(roleSubset);
      UUID auditId = auditOk(conn, ctx, scope.tenantId, ACTION_DELEGATION_ISSUE, "issue", traceId, "delegate,roles");
      UUID id = repository.insertDelegation(conn, scope.tenantId, scope.collegeId, scope.userId,
          delegateUserId, subsetJson, validFrom, validTo, traceId, auditId);
      Map<String, Object> out = new LinkedHashMap<String, Object>();
      out.put("id", id.toString());
      out.put("status", "ACTIVE");
      out.put("validFrom", validFrom.toInstant().toString());
      out.put("validTo", validTo.toInstant().toString());
      out.put("validityDays", Integer.valueOf(Cadm03DelegationGuards.FIXED_VALIDITY_DAYS));
      out.put("roleSubset", roleSubset);
      out.put("auditEventId", auditId == null ? null : auditId.toString());
      return out;
    });
  }

  public Map<String, Object> revokeDelegationRecord(CollegeScopeGuard.Scope scope, UUID delegationId, String traceId) {
    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    return executeMutationTx(scope, ctx, traceId, String.valueOf(delegationId), conn -> {
      ctx.requirePermission(conn, Cadm03PermissionMatrix.DELEGATE_MANAGE);
      Map<String, Object> row = repository.loadDelegation(conn, scope.collegeId, delegationId);
      if (row == null) throw notFound();
      if (!"ACTIVE".equals(String.valueOf(row.get("status")))) {
        throw new Cadm03WorkflowException("CADM03_BAD_STATE", "Only active delegations can be revoked.", 409);
      }
      UUID auditId = auditOk(conn, ctx, scope.tenantId, ACTION_DELEGATION_REVOKE, "revoke", traceId, "delegationId");
      repository.revokeDelegation(conn, delegationId, scope.userId, auditId);
      return envelope(delegationId, "REVOKED", auditId);
    });
  }

  private static UUID parseUuidField(Object raw) {
    if (raw == null) return null;
    String s = String.valueOf(raw);
    if (s.isEmpty() || "null".equals(s)) return null;
    try {
      return UUID.fromString(s);
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  private static String toJsonArray(List<String> roles) {
    StringBuilder sb = new StringBuilder("[");
    boolean first = true;
    for (String r : roles) {
      if (!first) sb.append(',');
      first = false;
      sb.append('"').append(r.replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
    }
    sb.append(']');
    return sb.toString();
  }
}