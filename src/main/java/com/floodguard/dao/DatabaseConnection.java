package com.floodguard.dao;

import com.floodguard.app.AppConfig;
import com.floodguard.exception.DatabaseException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Manages JDBC connections and explicit transaction boundaries against the configured MySQL database.
 */
public final class DatabaseConnection {

    private final AppConfig config;

    public DatabaseConnection() {
        this(AppConfig.load());
    }

    public DatabaseConnection(AppConfig config) {
        this.config = Objects.requireNonNull(config, "AppConfig must not be null");
    }

    /**
     * Opens a new JDBC connection using externalized credentials.
     *
     * @return open {@link Connection}
     */
    public Connection getConnection() {
        try {
            return DriverManager.getConnection(config.getDbUrl(), config.getDbUser(), config.getDbPassword());
        } catch (SQLException ex) {
            throw new DatabaseException("Unable to connect to MySQL database at " + config.getDbUrl(), ex);
        }
    }

    /**
     * Verifies database connectivity using a short validation check.
     *
     * @return true if the connection is valid
     */
    public boolean testConnection() {
        try (Connection conn = getConnection()) {
            return conn.isValid(3);
        } catch (SQLException ex) {
            throw new DatabaseException("Database connectivity validation failed", ex);
        }
    }

    /**
     * Executes a unit of JDBC work inside a single transaction, rolling back automatically on error.
     *
     * @param work transactional callback
     * @param <R>  return type
     * @return result produced by {@code work}
     */
    public <R> R executeInTransaction(SqlFunction<Connection, R> work) {
        try (Connection conn = getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                R result = work.apply(conn);
                conn.commit();
                return result;
            } catch (Exception ex) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
                if (ex instanceof DatabaseException dbEx) {
                    throw dbEx;
                }
                throw new DatabaseException("Transaction failed and was rolled back", ex);
            } finally {
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                    // Connection is about to close
                }
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to manage JDBC transaction", ex);
        }
    }

    @FunctionalInterface
    public interface SqlFunction<T, R> {
        R apply(T input) throws SQLException;
    }
}
