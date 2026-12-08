package com.campx.hrm.employee.persistence;

import com.campx.hrm.employee.security.Hrm01SecurityContext;
import com.campx.hrm.employee.util.JsonUtil;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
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
 * HikariCP PostgreSQL pool for HRM-01.
 * Enforces DEV-only environment guard and sets PostgreSQL RLS session context (SET LOCAL ROLE authenticated).
 */
public class Hrm01Database implements AutoCloseable {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm01Database.class);
    private static final String FORBIDDEN_PROD = "ekspahbsbwdpraaqfqui";
    private static final String BANNED_LEGACY = "kpwdvvcschankgggitnj";

    private final HikariDataSource dataSource;
    private final DataSource customDataSource;

    public Hrm01Database() {
        String jdbcUrl = firstNonBlank(System.getProperty("SUPABASE_JDBC_URL"), System.getenv("SUPABASE_JDBC_URL"));
        String user = firstNonBlank(System.getProperty("SUPABASE_USER"), System.getenv("SUPABASE_USER"));
        String pass = firstNonBlank(System.getProperty("SUPABASE_PASSWORD"), System.getenv("SUPABASE_PASSWORD"));

        if (jdbcUrl == null) {
            throw new IllegalStateException("SUPABASE_JDBC_URL must be configured for HRM-01.");
        }
        if (jdbcUrl.contains(FORBIDDEN_PROD) || (user != null && user.contains(FORBIDDEN_PROD))) {
            throw new SecurityException("FATAL: Refusing connection to forbidden production ref.");
        }
        if (jdbcUrl.contains(BANNED_LEGACY) || (user != null && user.contains(BANNED_LEGACY))) {
            throw new SecurityException("FATAL: Refusing connection to banned legacy staging ref.");
        }

        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(jdbcUrl);
        if (user != null) cfg.setUsername(user);
        if (pass != null) cfg.setPassword(pass);
        cfg.setMaximumPoolSize(8);
        cfg.setMinimumIdle(1);
        cfg.setConnectionTimeout(10000L);
        cfg.setPoolName("hrm01-hikari-pool");
        cfg.addDataSourceProperty("prepareThreshold", "0");
        this.dataSource = new HikariDataSource(cfg);
        this.customDataSource = this.dataSource;
        logger.info("HRM-01 HikariCP pool initialized");
    }

    public Hrm01Database(DataSource ds) {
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

    @FunctionalInterface
    public interface SqlWork<T> {
        T apply(Connection conn) throws SQLException;
    }

    public <T> T withTenantTransaction(Hrm01SecurityContext ctx, SqlWork<T> work) throws SQLException {
        try (Connection conn = customDataSource.getConnection()) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                applyRlsContext(conn, ctx);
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

    private static void applyRlsContext(Connection conn, Hrm01SecurityContext ctx) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("SET LOCAL ROLE authenticated");
        }
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", ctx.getUserId().toString());
        claims.put("tenant_id", ctx.getTenantId().toString());
        claims.put("role", "authenticated");
        Map<String, Object> appMeta = new LinkedHashMap<>();
        appMeta.put("tenant_id", ctx.getTenantId().toString());
        appMeta.put("role", ctx.getRoleCode());
        if (ctx.getCollegeId() != null) appMeta.put("college_id", ctx.getCollegeId().toString());
        if (ctx.getDepartmentId() != null) appMeta.put("department_id", ctx.getDepartmentId().toString());
        claims.put("app_metadata", appMeta);

        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, JsonUtil.toJson(claims));
            ps.execute();
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }

    @Override
    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}
