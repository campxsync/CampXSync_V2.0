package com.campx.cadm.auditcompliance.config;

import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

public class DatabaseConnectionManager implements AutoCloseable {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(DatabaseConnectionManager.class);
    private static volatile DatabaseConnectionManager defaultInstance;

    private final DatabaseConfig config;
    private HikariDataSource dataSource;
    private boolean initialized = false;
    private boolean closed = false;

    public DatabaseConnectionManager() {
        this(DatabaseConfig.load());
    }

    public DatabaseConnectionManager(DatabaseConfig config) {
        this.config = config;
    }

    public static DatabaseConnectionManager getInstance() {
        if (defaultInstance == null) {
            synchronized (DatabaseConnectionManager.class) {
                if (defaultInstance == null) defaultInstance = new DatabaseConnectionManager();
            }
        }
        return defaultInstance;
    }

    public synchronized void initialize() {
        if (closed) throw new IllegalStateException("DatabaseConnectionManager has already been closed");
        if (initialized && dataSource != null && !dataSource.isClosed()) return;
        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(config.getJdbcUrl());
        hikariConfig.setUsername(config.getUsername());
        hikariConfig.setPassword(config.getPassword());
        hikariConfig.setDriverClassName(config.getDriverClassName());
        hikariConfig.setMaximumPoolSize(config.getMaximumPoolSize());
        hikariConfig.setMinimumIdle(config.getMinimumIdle());
        hikariConfig.setConnectionTimeout(config.getConnectionTimeoutMs());
        hikariConfig.setIdleTimeout(config.getIdleTimeoutMs());
        hikariConfig.setMaxLifetime(config.getMaxLifetimeMs());
        hikariConfig.setPoolName(config.getPoolName());
        hikariConfig.addDataSourceProperty("prepareThreshold", "0");
        this.dataSource = new HikariDataSource(hikariConfig);
        this.initialized = true;
        logger.info("Initialized HikariCP datasource [{}]", config.getPoolName());
    }

    public synchronized DataSource getDataSource() {
        if (!initialized || dataSource == null) initialize();
        return dataSource;
    }

    public Connection getConnection() throws SQLException {
        return getDataSource().getConnection();
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        if (dataSource != null && !dataSource.isClosed()) dataSource.close();
        closed = true;
        initialized = false;
    }
}