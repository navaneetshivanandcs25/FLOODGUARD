package com.floodguard.dao;

import com.floodguard.model.MaintenanceRecordEntity;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.MaintenanceStatus;
import com.floodguard.model.enums.MaintenanceWorkType;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * JDBC DAO for maintenance work orders ({@code maintenance_records} table).
 */
public class MaintenanceDao extends AbstractJdbcDao implements BaseDao<MaintenanceRecordEntity> {

    public MaintenanceDao(DatabaseConnection db) {
        super(db);
    }

    @Override
    public Optional<MaintenanceRecordEntity> findById(long maintenanceId) {
        String sql = "SELECT * FROM maintenance_records WHERE maintenance_id = ?";
        return queryOne(sql, ps -> ps.setLong(1, maintenanceId), this::mapRow,
            "Failed to find maintenance record " + maintenanceId);
    }

    @Override
    public List<MaintenanceRecordEntity> findAll() {
        String sql = "SELECT * FROM maintenance_records ORDER BY scheduled_date DESC, maintenance_id DESC";
        return queryList(sql, ps -> {}, this::mapRow, "Failed to list maintenance records");
    }

    public List<MaintenanceRecordEntity> findByDrainId(long drainId) {
        String sql = "SELECT * FROM maintenance_records WHERE drain_id = ? ORDER BY scheduled_date DESC, maintenance_id DESC";
        return queryList(sql, ps -> ps.setLong(1, drainId), this::mapRow,
            "Failed to list maintenance records for drain " + drainId);
    }

    public List<MaintenanceRecordEntity> findByStatus(MaintenanceStatus status) {
        String sql = "SELECT * FROM maintenance_records WHERE status = ? ORDER BY scheduled_date ASC, maintenance_id DESC";
        return queryList(sql, ps -> ps.setString(1, status.name()), this::mapRow,
            "Failed to list maintenance records by status " + status);
    }

    public java.util.Set<Long> findOverduePendingDrainIds(java.time.LocalDate asOf) {
        String sql = """
            SELECT DISTINCT drain_id
            FROM maintenance_records
            WHERE status IN ('PENDING', 'IN_PROGRESS') AND scheduled_date < ?
            """;
        return new java.util.HashSet<>(queryList(sql, ps -> setNullableDate(ps, 1, asOf),
            rs -> rs.getLong("drain_id"), "Failed to find drains with overdue maintenance"));
    }

    public java.util.Map<MaintenanceStatus, Long> countByStatus() {
        String sql = "SELECT status, COUNT(*) AS cnt FROM maintenance_records GROUP BY status";
        java.util.Map<MaintenanceStatus, Long> counts = new java.util.EnumMap<>(MaintenanceStatus.class);
        for (MaintenanceStatus s : MaintenanceStatus.values()) {
            counts.put(s, 0L);
        }
        queryList(sql, ps -> {}, rs -> {
            counts.put(MaintenanceStatus.valueOf(rs.getString("status")), rs.getLong("cnt"));
            return null;
        }, "Failed to count maintenance records by status");
        return counts;
    }

    @Override
    public long save(MaintenanceRecordEntity rec) {
        String sql = """
            INSERT INTO maintenance_records (drain_id, work_type, status, scheduled_date,
                completed_date, pre_condition, post_condition, cost_estimate, assigned_team,
                remarks, data_source)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        long id = executeInsertAndGetKey(sql, ps -> bindRecord(ps, rec, false),
            "Failed to insert maintenance record for drain " + rec.getDrainId());
        rec.setMaintenanceId(id);
        return id;
    }

    @Override
    public boolean update(MaintenanceRecordEntity rec) {
        String sql = """
            UPDATE maintenance_records
            SET drain_id = ?, work_type = ?, status = ?, scheduled_date = ?, completed_date = ?,
                pre_condition = ?, post_condition = ?, cost_estimate = ?, assigned_team = ?,
                remarks = ?, data_source = ?
            WHERE maintenance_id = ?
            """;
        return executeUpdate(sql, ps -> bindRecord(ps, rec, true),
            "Failed to update maintenance record " + rec.getMaintenanceId()) > 0;
    }

    public boolean update(java.sql.Connection conn, MaintenanceRecordEntity rec) {
        String sql = """
            UPDATE maintenance_records
            SET drain_id = ?, work_type = ?, status = ?, scheduled_date = ?, completed_date = ?,
                pre_condition = ?, post_condition = ?, cost_estimate = ?, assigned_team = ?,
                remarks = ?, data_source = ?
            WHERE maintenance_id = ?
            """;
        return executeUpdate(conn, sql, ps -> bindRecord(ps, rec, true),
            "Failed to update maintenance record " + rec.getMaintenanceId()) > 0;
    }

    @Override
    public boolean deleteById(long maintenanceId) {
        String sql = "DELETE FROM maintenance_records WHERE maintenance_id = ?";
        return executeUpdate(sql, ps -> ps.setLong(1, maintenanceId),
            "Failed to delete maintenance record " + maintenanceId) > 0;
    }

    private void bindRecord(PreparedStatement ps, MaintenanceRecordEntity m, boolean forUpdate) throws SQLException {
        int i = 1;
        ps.setLong(i++, m.getDrainId());
        ps.setString(i++, m.getWorkType().name());
        ps.setString(i++, m.getStatus().name());
        setNullableDate(ps, i++, m.getScheduledDate());
        setNullableDate(ps, i++, m.getCompletedDate());
        ps.setString(i++, m.getPreCondition().name());
        ps.setString(i++, m.getPostCondition() == null ? null : m.getPostCondition().name());
        setNullableDecimal(ps, i++, m.getCostEstimate());
        ps.setString(i++, m.getAssignedTeam());
        ps.setString(i++, m.getRemarks());
        ps.setString(i++, m.getDataSource().name());
        if (forUpdate) {
            ps.setLong(i, m.getMaintenanceId());
        }
    }

    private MaintenanceRecordEntity mapRow(ResultSet rs) throws SQLException {
        MaintenanceRecordEntity m = new MaintenanceRecordEntity();
        m.setMaintenanceId(rs.getLong("maintenance_id"));
        m.setDrainId(rs.getLong("drain_id"));
        m.setWorkType(MaintenanceWorkType.valueOf(rs.getString("work_type")));
        m.setStatus(MaintenanceStatus.valueOf(rs.getString("status")));
        m.setScheduledDate(getNullableLocalDate(rs, "scheduled_date"));
        m.setCompletedDate(getNullableLocalDate(rs, "completed_date"));
        m.setPreCondition(DrainCondition.valueOf(rs.getString("pre_condition")));
        String postCond = rs.getString("post_condition");
        m.setPostCondition(postCond == null ? null : DrainCondition.valueOf(postCond));
        m.setCostEstimate(rs.getBigDecimal("cost_estimate"));
        m.setAssignedTeam(rs.getString("assigned_team"));
        m.setRemarks(rs.getString("remarks"));
        m.setDataSource(DataSourceType.valueOf(rs.getString("data_source")));
        m.setCreatedAt(getNullableInstant(rs, "created_at"));
        return m;
    }
}
