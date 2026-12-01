package com.floodguard.dao;

import com.floodguard.exception.DatabaseException;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Shared JDBC helper base class providing parameterized query execution,
 * generated key extraction, and nullable parameter binding across all DAOs.
 */
public abstract class AbstractJdbcDao {

    protected final DatabaseConnection db;

    protected AbstractJdbcDao(DatabaseConnection db) {
        this.db = db;
    }

    @FunctionalInterface
    protected interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    @FunctionalInterface
    protected interface StatementBinder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    protected <T> Optional<T> queryOne(String sql, StatementBinder binder, RowMapper<T> mapper, String context) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapper.map(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException(context, ex);
        }
    }

    protected <T> List<T> queryList(String sql, StatementBinder binder, RowMapper<T> mapper, String context) {
        List<T> results = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapper.map(rs));
                }
            }
            return results;
        } catch (SQLException ex) {
            throw new DatabaseException(context, ex);
        }
    }

    protected long executeInsertAndGetKey(String sql, StatementBinder binder, String context) {
        try (Connection conn = db.getConnection()) {
            return executeInsertAndGetKey(conn, sql, binder, context);
        } catch (SQLException ex) {
            throw new DatabaseException(context, ex);
        }
    }

    protected long executeInsertAndGetKey(Connection conn, String sql, StatementBinder binder, String context) {
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            binder.bind(ps);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new DatabaseException(context + ": no generated key returned");
            }
        } catch (SQLException ex) {
            throw new DatabaseException(context, ex);
        }
    }

    @FunctionalInterface
    protected interface ItemBinder<T> {
        void bind(PreparedStatement ps, T item) throws SQLException;
    }

    protected int executeUpdate(String sql, StatementBinder binder, String context) {
        try (Connection conn = db.getConnection()) {
            return executeUpdate(conn, sql, binder, context);
        } catch (SQLException ex) {
            throw new DatabaseException(context, ex);
        }
    }

    protected int executeUpdate(Connection conn, String sql, StatementBinder binder, String context) {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            binder.bind(ps);
            return ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException(context, ex);
        }
    }

    protected <T> int executeBatch(String sql, List<T> items, ItemBinder<T> binder, int chunkSize, String context) {
        if (items == null || items.isEmpty()) {
            return 0;
        }
        return db.executeInTransaction(conn -> {
            int totalAffected = 0;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                int count = 0;
                for (T item : items) {
                    binder.bind(ps, item);
                    ps.addBatch();
                    count++;
                    if (count % chunkSize == 0) {
                        totalAffected += sumBatchCounts(ps.executeBatch());
                    }
                }
                if (count % chunkSize != 0) {
                    totalAffected += sumBatchCounts(ps.executeBatch());
                }
            } catch (SQLException ex) {
                throw new DatabaseException(context, ex);
            }
            return totalAffected;
        });
    }

    protected long countRows(String tableName, String context) {
        String sql = "SELECT COUNT(*) FROM " + tableName;
        return queryOne(sql, ps -> {}, rs -> rs.getLong(1), context).orElse(0L);
    }

    private static int sumBatchCounts(int[] counts) {
        int sum = 0;
        for (int c : counts) {
            if (c > 0) {
                sum += c;
            } else if (c == Statement.SUCCESS_NO_INFO) {
                sum += 1;
            }
        }
        return sum;
    }

    protected static void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    protected static void setNullableLong(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.BIGINT);
        } else {
            ps.setLong(index, value);
        }
    }

    protected static void setNullableDouble(PreparedStatement ps, int index, Double value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DOUBLE);
        } else {
            ps.setDouble(index, value);
        }
    }

    protected static void setNullableDate(PreparedStatement ps, int index, LocalDate value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DATE);
        } else {
            ps.setDate(index, Date.valueOf(value));
        }
    }

    protected static void setNullableDecimal(PreparedStatement ps, int index, BigDecimal value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DECIMAL);
        } else {
            ps.setBigDecimal(index, value);
        }
    }

    protected static Integer getNullableInt(ResultSet rs, String col) throws SQLException {
        int val = rs.getInt(col);
        return rs.wasNull() ? null : val;
    }

    protected static Long getNullableLong(ResultSet rs, String col) throws SQLException {
        long val = rs.getLong(col);
        return rs.wasNull() ? null : val;
    }

    protected static Double getNullableDouble(ResultSet rs, String col) throws SQLException {
        double val = rs.getDouble(col);
        return rs.wasNull() ? null : val;
    }

    protected static LocalDate getNullableLocalDate(ResultSet rs, String col) throws SQLException {
        Date d = rs.getDate(col);
        return d == null ? null : d.toLocalDate();
    }

    protected static Instant getNullableInstant(ResultSet rs, String col) throws SQLException {
        Timestamp ts = rs.getTimestamp(col);
        return ts == null ? null : ts.toInstant();
    }
}
