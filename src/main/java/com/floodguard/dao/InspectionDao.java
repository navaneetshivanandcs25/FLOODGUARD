package com.floodguard.dao;

import com.floodguard.model.InspectionRecord;
import com.floodguard.model.enums.BlockageSeverity;
import com.floodguard.model.enums.DamageSeverity;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.InspectionStatus;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * JDBC DAO for drain inspection records ({@code inspections} table).
 */
public class InspectionDao extends AbstractJdbcDao implements BaseDao<InspectionRecord> {

    public InspectionDao(DatabaseConnection db) {
        super(db);
    }

    @Override
    public Optional<InspectionRecord> findById(long inspectionId) {
        String sql = "SELECT * FROM inspections WHERE inspection_id = ?";
        return queryOne(sql, ps -> ps.setLong(1, inspectionId), this::mapRow,
            "Failed to find inspection " + inspectionId);
    }

    @Override
    public List<InspectionRecord> findAll() {
        String sql = "SELECT * FROM inspections ORDER BY inspection_date DESC, inspection_id DESC";
        return queryList(sql, ps -> {}, this::mapRow, "Failed to list inspections");
    }

    public List<InspectionRecord> findByDrainId(long drainId) {
        String sql = "SELECT * FROM inspections WHERE drain_id = ? ORDER BY inspection_date DESC, inspection_id DESC";
        return queryList(sql, ps -> ps.setLong(1, drainId), this::mapRow,
            "Failed to list inspections for drain " + drainId);
    }

    public List<InspectionRecord> findRecent(int limit) {
        String sql = "SELECT * FROM inspections ORDER BY inspection_date DESC, inspection_id DESC LIMIT ?";
        return queryList(sql, ps -> ps.setInt(1, limit), this::mapRow,
            "Failed to list recent inspections");
    }

    public Optional<InspectionRecord> findLatestCompletedByDrainId(long drainId) {
        String sql = """
            SELECT * FROM inspections
            WHERE drain_id = ? AND status = 'COMPLETED'
            ORDER BY inspection_date DESC, inspection_id DESC
            LIMIT 1
            """;
        return queryOne(sql, ps -> ps.setLong(1, drainId), this::mapRow,
            "Failed to find latest completed inspection for drain " + drainId);
    }

    public java.util.Map<Long, InspectionRecord> findLatestCompletedPerDrain() {
        String sql = """
            SELECT i.*
            FROM inspections i
            INNER JOIN (
                SELECT drain_id, MAX(inspection_id) AS max_id
                FROM inspections
                WHERE status = 'COMPLETED'
                GROUP BY drain_id
            ) latest ON i.inspection_id = latest.max_id
            """;
        java.util.Map<Long, InspectionRecord> map = new java.util.HashMap<>();
        for (InspectionRecord rec : queryList(sql, ps -> {}, this::mapRow,
            "Failed to load latest completed inspections")) {
            map.put(rec.getDrainId(), rec);
        }
        return map;
    }

    @Override
    public long save(InspectionRecord insp) {
        String sql = """
            INSERT INTO inspections (drain_id, inspector_name, inspection_date, blockage_severity,
                damage_severity, overall_condition, status, remarks, data_source)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        long id = executeInsertAndGetKey(sql, ps -> bindInspection(ps, insp, false),
            "Failed to insert inspection for drain " + insp.getDrainId());
        insp.setInspectionId(id);
        return id;
    }

    public long save(java.sql.Connection conn, InspectionRecord insp) {
        String sql = """
            INSERT INTO inspections (drain_id, inspector_name, inspection_date, blockage_severity,
                damage_severity, overall_condition, status, remarks, data_source)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        long id = executeInsertAndGetKey(conn, sql, ps -> bindInspection(ps, insp, false),
            "Failed to insert inspection for drain " + insp.getDrainId());
        insp.setInspectionId(id);
        return id;
    }

    @Override
    public boolean update(InspectionRecord insp) {
        String sql = """
            UPDATE inspections
            SET drain_id = ?, inspector_name = ?, inspection_date = ?, blockage_severity = ?,
                damage_severity = ?, overall_condition = ?, status = ?, remarks = ?, data_source = ?
            WHERE inspection_id = ?
            """;
        return executeUpdate(sql, ps -> bindInspection(ps, insp, true),
            "Failed to update inspection " + insp.getInspectionId()) > 0;
    }

    @Override
    public boolean deleteById(long inspectionId) {
        String sql = "DELETE FROM inspections WHERE inspection_id = ?";
        return executeUpdate(sql, ps -> ps.setLong(1, inspectionId),
            "Failed to delete inspection " + inspectionId) > 0;
    }

    private void bindInspection(PreparedStatement ps, InspectionRecord r, boolean forUpdate) throws SQLException {
        int i = 1;
        ps.setLong(i++, r.getDrainId());
        ps.setString(i++, r.getInspectorName());
        setNullableDate(ps, i++, r.getInspectionDate());
        ps.setString(i++, r.getBlockageSeverity().name());
        ps.setString(i++, r.getDamageSeverity().name());
        ps.setString(i++, r.getOverallCondition().name());
        ps.setString(i++, r.getStatus().name());
        ps.setString(i++, r.getRemarks());
        ps.setString(i++, r.getDataSource().name());
        if (forUpdate) {
            ps.setLong(i, r.getInspectionId());
        }
    }

    private InspectionRecord mapRow(ResultSet rs) throws SQLException {
        InspectionRecord r = new InspectionRecord();
        r.setInspectionId(rs.getLong("inspection_id"));
        r.setDrainId(rs.getLong("drain_id"));
        r.setInspectorName(rs.getString("inspector_name"));
        r.setInspectionDate(getNullableLocalDate(rs, "inspection_date"));
        r.setBlockageSeverity(BlockageSeverity.valueOf(rs.getString("blockage_severity")));
        r.setDamageSeverity(DamageSeverity.valueOf(rs.getString("damage_severity")));
        r.setOverallCondition(DrainCondition.valueOf(rs.getString("overall_condition")));
        r.setStatus(InspectionStatus.valueOf(rs.getString("status")));
        r.setRemarks(rs.getString("remarks"));
        r.setDataSource(DataSourceType.valueOf(rs.getString("data_source")));
        r.setCreatedAt(getNullableInstant(rs, "created_at"));
        return r;
    }
}
