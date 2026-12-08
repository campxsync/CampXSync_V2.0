package com.campx.document.retention;

import com.campx.document.Actor;
import com.campx.document.config.DatabaseConnectionManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Reads Institute Administration retention configuration ({@code cfg.data_retention_policies}).
 * Never invents a duration — missing/invalid config yields {@link Resolution#UNCONFIGURED}.
 */
public class InstituteRetentionPolicyResolver {

    public static final String ENTITY_CADM07_EVIDENCE = "CADM07_EVIDENCE";

    public enum Resolution {
        CONFIGURED,
        UNCONFIGURED,
        UNAVAILABLE
    }

    public static final class PolicyDecision {
        public final Resolution resolution;
        public final String policyCode;
        public final Integer retentionDays;
        public final String action;
        public final String message;

        public PolicyDecision(Resolution resolution, String policyCode, Integer retentionDays, String action, String message) {
            this.resolution = resolution;
            this.policyCode = policyCode;
            this.retentionDays = retentionDays;
            this.action = action;
            this.message = message;
        }

        public static PolicyDecision unconfigured(String message) {
            return new PolicyDecision(Resolution.UNCONFIGURED, null, null, null, message);
        }

        public static PolicyDecision unavailable(String message) {
            return new PolicyDecision(Resolution.UNAVAILABLE, null, null, null, message);
        }
    }

    private final DatabaseConnectionManager db;

    public InstituteRetentionPolicyResolver() {
        this(null);
    }

    public InstituteRetentionPolicyResolver(DatabaseConnectionManager db) {
        this.db = db;
    }

    public PolicyDecision resolveCadm07Evidence(Actor actor) {
        return resolve(actor, ENTITY_CADM07_EVIDENCE);
    }

    public PolicyDecision resolve(Actor actor, String entityType) {
        if (db == null) {
            // Unit/in-memory profiles: expose gap rather than inventing days.
            return PolicyDecision.unconfigured(
                    "Institute Administration retention policy for " + entityType
                            + " is not configured (no duration published). Data preserved.");
        }
        try (Connection conn = db.getConnection()) {
            String sql = "SELECT policy_code, retention_days, action FROM cfg.data_retention_policies "
                    + "WHERE deleted_at IS NULL AND upper(entity_type) = upper(?) "
                    + "ORDER BY updated_at DESC NULLS LAST, created_at DESC LIMIT 1";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, entityType);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return PolicyDecision.unconfigured(
                                "No cfg.data_retention_policies row for entity_type=" + entityType
                                        + ". Owner must configure duration; data preserved.");
                    }
                    String code = rs.getString("policy_code");
                    int days = rs.getInt("retention_days");
                    if (rs.wasNull() || days <= 0) {
                        return PolicyDecision.unconfigured(
                                "Retention policy " + code + " has no positive retention_days. Data preserved.");
                    }
                    String action = rs.getString("action");
                    return new PolicyDecision(Resolution.CONFIGURED, code, Integer.valueOf(days), action,
                            "Configured retention_days=" + days);
                }
            }
        } catch (SQLException ex) {
            return PolicyDecision.unavailable("Retention policy lookup unavailable: " + ex.getMessage());
        }
    }

    public Optional<Integer> configuredDaysOrEmpty(Actor actor, String entityType) {
        PolicyDecision d = resolve(actor, entityType);
        if (d.resolution != Resolution.CONFIGURED || d.retentionDays == null) {
            return Optional.empty();
        }
        return Optional.of(d.retentionDays);
    }
}
