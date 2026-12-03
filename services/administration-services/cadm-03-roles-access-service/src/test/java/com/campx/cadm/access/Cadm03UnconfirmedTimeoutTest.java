package com.campx.cadm.access;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.access.config.DatabaseConfig;
import com.campx.cadm.access.config.DatabaseConnectionManager;
import com.campx.cadm.access.repository.PostgresCadm03Repository;
import com.campx.cadm.access.security.CollegeScopeGuard;
import com.campx.cadm.access.service.Cadm03MutationService;
import com.campx.cadm.access.workflow.Cadm03WorkflowException;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-03 US-028 automated service-level fault test.
 * Injects a failure in shared IAM confirmation (callAssignRole) after the request
 * is recorded in APPLYING and before confirmation, without any product hook or DB change.
 */
public class Cadm03UnconfirmedTimeoutTest {

    @After
    public void tearDown() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
    }

    @Test
    public void timeoutBeforeIamConfirmationTransitionsToUnconfirmedAndNeverActive() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R10,R31");
        final UUID tenantId = UUID.randomUUID();
        final UUID collegeId = UUID.randomUUID();
        final UUID actorId = UUID.randomUUID();
        final UUID subjectId = UUID.randomUUID();
        final UUID requestId = UUID.randomUUID();
        final UUID auditId = UUID.randomUUID();

        final List<String> transitions = new ArrayList<String>();
        final boolean[] iamIdSet = new boolean[]{false};

        DatabaseConnectionManager stubDb = new DatabaseConnectionManager((DatabaseConfig) null) {
            @Override
            public Connection getConnection() {
                return createStubConnection(auditId);
            }
        };

        PostgresCadm03Repository faultRepo = new PostgresCadm03Repository() {
            @Override
            public Map<String, Object> loadRequest(Connection conn, UUID cid, UUID rid) {
                Map<String, Object> row = new LinkedHashMap<String, Object>();
                row.put("id", requestId.toString());
                row.put("subjectUserId", subjectId.toString());
                row.put("requesterUserId", actorId.toString());
                row.put("roleCode", "REGISTRAR");
                row.put("status", "APPROVED");
                row.put("collegeId", collegeId.toString());
                return row;
            }

            @Override
            public void transitionStatus(Connection conn, UUID rid, String fromStatus, String toStatus,
                                         UUID actor, String note, UUID auditEventId) {
                transitions.add(fromStatus + "->" + toStatus);
            }

            @Override
            public UUID callAssignRole(Connection conn, UUID subjectUserId, String roleCode, UUID tid,
                                       UUID cid, UUID departmentId, Timestamp validFrom, Timestamp validTo,
                                       String idempotencyKey) throws SQLException {
                throw new SQLException("Simulated IAM confirmation timeout");
            }

            @Override
            public void setIamAssignmentId(Connection conn, UUID rid, UUID iamAssignmentId) {
                iamIdSet[0] = true;
            }
        };

        Cadm03MutationService service = new Cadm03MutationService(stubDb, faultRepo);
        CollegeScopeGuard.Scope scope = new CollegeScopeGuard.Scope(
                actorId, tenantId, collegeId, "COLLEGE_ADMIN");

        try {
            service.apply(scope, requestId, "trace-us028-timeout");
            Assert.fail("Expected Cadm03WorkflowException with CADM03_UNCONFIRMED");
        } catch (Cadm03WorkflowException ex) {
            Assert.assertEquals(503, ex.getHttpStatus());
            Assert.assertEquals("CADM03_UNCONFIRMED", ex.getErrorCode());
        }

        Assert.assertFalse("IAM assignment ID must not be recorded on timeout", iamIdSet[0]);
        Assert.assertEquals(2, transitions.size());
        Assert.assertEquals("APPROVED->APPLYING", transitions.get(0));
        Assert.assertEquals("APPLYING->UNCONFIRMED", transitions.get(1));
        for (String t : transitions) {
            Assert.assertFalse("Unconfirmed timeout must never transition to ACTIVE", t.endsWith("->ACTIVE"));
        }
    }

    private static Connection createStubConnection(final UUID auditId) {
        final Statement stmtProxy = (Statement) Proxy.newProxyInstance(
                Statement.class.getClassLoader(),
                new Class<?>[]{Statement.class},
                (proxy, method, args) -> {
                    if ("execute".equals(method.getName())) return Boolean.TRUE;
                    return null;
                });

        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("getAutoCommit".equals(name)) return Boolean.TRUE;
                    if ("createStatement".equals(name)) return stmtProxy;
                    if ("prepareStatement".equals(name)) {
                        String sql = args != null && args.length > 0 ? String.valueOf(args[0]) : "";
                        return createStubPreparedStatement(sql, auditId);
                    }
                    if ("isClosed".equals(name)) return Boolean.FALSE;
                    return null;
                });
    }

    private static PreparedStatement createStubPreparedStatement(final String sql, final UUID auditId) {
        final ResultSet rsProxy = (ResultSet) Proxy.newProxyInstance(
                ResultSet.class.getClassLoader(),
                new Class<?>[]{ResultSet.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("next".equals(name)) return Boolean.TRUE;
                    if ("getObject".equals(name)) return auditId;
                    if ("getBoolean".equals(name)) return Boolean.TRUE;
                    return null;
                });

        return (PreparedStatement) Proxy.newProxyInstance(
                PreparedStatement.class.getClassLoader(),
                new Class<?>[]{PreparedStatement.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("executeQuery".equals(name)) return rsProxy;
                    if ("executeUpdate".equals(name)) return Integer.valueOf(1);
                    if ("execute".equals(name)) return Boolean.TRUE;
                    return null;
                });
    }
}
