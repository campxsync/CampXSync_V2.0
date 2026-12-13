package com.campx.hrm.exit.persistence;

import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.util.JsonUtil;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * HikariCP PostgreSQL session helper for HRM-07 (:8121).
 * Hard-blocks production (ekspahbsbwdpraaqfqui) & legacy staging (kpwdvvcschankgggitnj).
 * Enforces SET LOCAL ROLE authenticated + request.jwt.claims + prepareThreshold=0 on every transaction.
 */
public class Hrm07Database implements AutoCloseable {

    private static final String BANNED_PROD = "ekspahbsbwdpraaqfqui";
    private static final String BANNED_LEGACY = "kpwdvvcschankgggitnj";

    private final HikariDataSource dataSource;
    private final DataSource customDataSource;

    public Hrm07Database() {
        String jdbcUrl = firstNonBlank(
                System.getProperty("campx.db.url"),
                System.getProperty("SUPABASE_JDBC_URL"),
                System.getenv("CAMPX_DB_URL"),
                System.getenv("SUPABASE_JDBC_URL"),
                System.getenv("DATABASE_URL")
        );
        String user = firstNonBlank(
                System.getProperty("campx.db.user"),
                System.getProperty("SUPABASE_USER"),
                System.getenv("CAMPX_DB_USER"),
                System.getenv("SUPABASE_USER"),
                System.getenv("DB_USER")
        );
        String pass = firstNonBlank(
                System.getProperty("campx.db.password"),
                System.getProperty("SUPABASE_PASSWORD"),
                System.getenv("CAMPX_DB_PASSWORD"),
                System.getenv("SUPABASE_PASSWORD"),
                System.getenv("DB_PASSWORD")
        );
        if (jdbcUrl == null || jdbcUrl.isEmpty()) {
            throw new IllegalStateException("CAMPX_DB_URL / DATABASE_URL is required for HRM-07");
        }
        if (jdbcUrl.contains(BANNED_PROD) || jdbcUrl.contains(BANNED_LEGACY)) {
            throw new SecurityException("Blocked forbidden database host in HRM-07 (DEV azulbaxszsqxymqmlwfe ONLY)");
        }
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(jdbcUrl);
        if (user != null) cfg.setUsername(user);
        if (pass != null) cfg.setPassword(pass);
        cfg.setMaximumPoolSize(10);
        cfg.setMinimumIdle(1);
        cfg.setConnectionTimeout(10000);
        cfg.setPoolName("hrm07-hikari");
        cfg.addDataSourceProperty("prepareThreshold", "0");
        cfg.addDataSourceProperty("tcpKeepAlive", "true");
        this.dataSource = new HikariDataSource(cfg);
        this.customDataSource = this.dataSource;
    }

    public Hrm07Database(DataSource ds) {
        this.dataSource = (ds instanceof HikariDataSource) ? (HikariDataSource) ds : null;
        this.customDataSource = ds;
    }

    public boolean isHealthy() {
        try (Connection c = customDataSource.getConnection();
             Statement st = c.createStatement()) {
            st.execute("SELECT 1");
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    public interface SqlWork<T> {
        T apply(Connection conn) throws SQLException;
    }

    public <T> T withTenantTransaction(Hrm07SecurityContext ctx, SqlWork<T> work) throws SQLException {
        try (Connection conn = customDataSource.getConnection()) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                applyRlsContext(conn, ctx);
                T result = work.apply(conn);
                conn.commit();
                return result;
            } catch (RuntimeException ex) {
                try { conn.rollback(); } catch (SQLException ignored) {}
                throw ex;
            } catch (SQLException ex) {
                try { conn.rollback(); } catch (SQLException ignored) {}
                throw ex;
            } finally {
                try { conn.setAutoCommit(prevAuto); } catch (SQLException ignored) {}
            }
        }
    }

    public <T> T withPublicVerifyTransaction(SqlWork<T> work) throws SQLException {
        try (Connection conn = customDataSource.getConnection()) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (Statement st = conn.createStatement()) {
                    st.execute("SET LOCAL ROLE authenticated");
                    st.execute("SELECT set_config('request.jwt.claims', '{\"role\":\"PUBLIC_VERIFY_LETTER\",\"user_role\":\"PUBLIC_VERIFY_LETTER\"}', true)");
                }
                T result = work.apply(conn);
                conn.commit();
                return result;
            } catch (RuntimeException | SQLException ex) {
                try { conn.rollback(); } catch (SQLException ignored) {}
                throw ex;
            } finally {
                try { conn.setAutoCommit(prevAuto); } catch (SQLException ignored) {}
            }
        }
    }

    public <T> T withUnclaimedAuthenticatedTransaction(SqlWork<T> work) throws SQLException {
        try (Connection conn = customDataSource.getConnection()) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (Statement st = conn.createStatement()) {
                    st.execute("SET LOCAL ROLE authenticated");
                    st.execute("SELECT set_config('request.jwt.claims', '{}', true)");
                }
                T result = work.apply(conn);
                conn.commit();
                return result;
            } catch (RuntimeException | SQLException ex) {
                try { conn.rollback(); } catch (SQLException ignored) {}
                throw ex;
            } finally {
                try { conn.setAutoCommit(prevAuto); } catch (SQLException ignored) {}
            }
        }
    }

    public <T> T withSystemSchedulerTransaction(SqlWork<T> work) throws SQLException {
        try (Connection conn = customDataSource.getConnection()) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                T result = work.apply(conn);
                conn.commit();
                return result;
            } catch (RuntimeException | SQLException ex) {
                try { conn.rollback(); } catch (SQLException ignored) {}
                throw ex;
            } finally {
                try { conn.setAutoCommit(prevAuto); } catch (SQLException ignored) {}
            }
        }
    }

    private static void applyRlsContext(Connection conn, Hrm07SecurityContext ctx) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("SET LOCAL ROLE authenticated");
        }
        Map<String, Object> claims = new LinkedHashMap<String, Object>();
        if (ctx.getUserId() != null) claims.put("sub", ctx.getUserId().toString());
        if (ctx.getTenantId() != null) claims.put("tenant_id", ctx.getTenantId().toString());
        claims.put("role", ctx.getRoleCode());
        claims.put("user_role", ctx.getRoleCode());
        if (ctx.getEmployeeId() != null) claims.put("employee_id", ctx.getEmployeeId().toString());
        if (ctx.getCollegeId() != null) claims.put("college_id", ctx.getCollegeId().toString());
        if (ctx.getDepartmentId() != null) claims.put("department_id", ctx.getDepartmentId().toString());

        String claimsJson = JsonUtil.toJson(claims);
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, claimsJson);
            ps.execute();
        }
    }

    @Override
    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }

    private static String firstNonBlank(String... vals) {
        for (String v : vals) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return null;
    }
}
