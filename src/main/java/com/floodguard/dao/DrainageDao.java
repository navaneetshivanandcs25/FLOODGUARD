package com.floodguard.dao;

import com.floodguard.model.DrainageRecord;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.DrainType;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * JDBC DAO for stormwater drainage infrastructure ({@code drainage_locations} table).
 */
public class DrainageDao extends AbstractJdbcDao implements BaseDao<DrainageRecord> {

    public DrainageDao(DatabaseConnection db) {
        super(db);
    }

    @Override
    public Optional<DrainageRecord> findById(long drainId) {
        String sql = "SELECT * FROM drainage_locations WHERE drain_id = ?";
        return queryOne(sql, ps -> ps.setLong(1, drainId), this::mapRow,
            "Failed to find drainage record " + drainId);
    }

    public Optional<DrainageRecord> findByCode(String drainCode) {
        String sql = "SELECT * FROM drainage_locations WHERE drain_code = ?";
        return queryOne(sql, ps -> ps.setString(1, drainCode), this::mapRow,
            "Failed to find drainage record by code " + drainCode);
    }

    @Override
    public List<DrainageRecord> findAll() {
        String sql = "SELECT * FROM drainage_locations ORDER BY drain_id";
        return queryList(sql, ps -> {}, this::mapRow, "Failed to list drainage records");
    }

    public List<DrainageRecord> findByType(DrainType type) {
        String sql = "SELECT * FROM drainage_locations WHERE drain_type = ? ORDER BY drain_code";
        return queryList(sql, ps -> ps.setString(1, type.name()), this::mapRow,
            "Failed to list drainage records by type " + type);
    }

    @Override
    public long save(DrainageRecord drain) {
        String sql = """
            INSERT INTO drainage_locations (drain_code, external_object_id, drain_type, ward_num,
                location_name, centroid_lat, centroid_lon, computed_length_m, raw_length_val,
                geometry_type, geometry_summary, current_condition, last_inspection_date,
                last_maintenance_date, description, data_source)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        long id = executeInsertAndGetKey(sql, ps -> bindDrain(ps, drain, false),
            "Failed to insert drainage record " + drain.getDrainCode());
        drain.setDrainId(id);
        return id;
    }

    @Override
    public boolean update(DrainageRecord drain) {
        String sql = """
            UPDATE drainage_locations
            SET drain_code = ?, external_object_id = ?, drain_type = ?, ward_num = ?,
                location_name = ?, centroid_lat = ?, centroid_lon = ?, computed_length_m = ?,
                raw_length_val = ?, geometry_type = ?, geometry_summary = ?, current_condition = ?,
                last_inspection_date = ?, last_maintenance_date = ?, description = ?, data_source = ?
            WHERE drain_id = ?
            """;
        return executeUpdate(sql, ps -> bindDrain(ps, drain, true),
            "Failed to update drainage record " + drain.getDrainId()) > 0;
    }

    @Override
    public boolean deleteById(long drainId) {
        String sql = "DELETE FROM drainage_locations WHERE drain_id = ?";
        return executeUpdate(sql, ps -> ps.setLong(1, drainId),
            "Failed to delete drainage record " + drainId) > 0;
    }

    public int insertBatch(List<DrainageRecord> drains) {
        String sql = """
            INSERT INTO drainage_locations (drain_code, external_object_id, drain_type, ward_num,
                location_name, centroid_lat, centroid_lon, computed_length_m, raw_length_val,
                geometry_type, geometry_summary, current_condition, last_inspection_date,
                last_maintenance_date, description, data_source)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        return executeBatch(sql, drains, (ps, d) -> bindDrain(ps, d, false), 500,
            "Failed to batch insert drainage records");
    }

    public int updateWardLinksBatch(List<DrainageRecord> drains) {
        String sql = "UPDATE drainage_locations SET ward_num = ?, description = ? WHERE drain_id = ?";
        return executeBatch(sql, drains, (ps, d) -> {
            setNullableInt(ps, 1, d.getWardNum());
            ps.setString(2, d.getDescription());
            ps.setLong(3, d.getDrainId());
        }, 500, "Failed to batch update drain ward inferences");
    }

    public java.util.Set<String> findAllDrainCodes() {
        String sql = "SELECT drain_code FROM drainage_locations";
        return new java.util.HashSet<>(queryList(sql, ps -> {}, rs -> rs.getString(1),
            "Failed to load existing drain codes"));
    }

    public long countAll() {
        return countRows("drainage_locations", "Failed to count drainage records");
    }

    public long countNeedingInspection(java.time.LocalDate asOf) {
        String sql = """
            SELECT COUNT(*) FROM drainage_locations
            WHERE current_condition = 'UNINSPECTED'
               OR last_inspection_date IS NULL
               OR (drain_type = 'PRIMARY' AND DATEDIFF(?, last_inspection_date) >= 90)
               OR (drain_type = 'SECONDARY' AND DATEDIFF(?, last_inspection_date) >= 180)
               OR (drain_type = 'TERTIARY' AND DATEDIFF(?, last_inspection_date) >= 365)
            """;
        return queryOne(sql, ps -> {
            setNullableDate(ps, 1, asOf);
            setNullableDate(ps, 2, asOf);
            setNullableDate(ps, 3, asOf);
        }, rs -> rs.getLong(1), "Failed to count drains needing inspection").orElse(0L);
    }

    public java.util.Map<DrainCondition, Long> countByCondition() {
        String sql = "SELECT current_condition, COUNT(*) AS cnt FROM drainage_locations GROUP BY current_condition";
        java.util.Map<DrainCondition, Long> counts = new java.util.EnumMap<>(DrainCondition.class);
        for (DrainCondition c : DrainCondition.values()) {
            counts.put(c, 0L);
        }
        queryList(sql, ps -> {}, rs -> {
            counts.put(DrainCondition.valueOf(rs.getString("current_condition")), rs.getLong("cnt"));
            return null;
        }, "Failed to count drains by condition");
        return counts;
    }

    public void updateConditionAndInspectionDate(java.sql.Connection conn, long drainId,
                                                 DrainCondition condition, java.time.LocalDate inspectionDate) {
        String sql = """
            UPDATE drainage_locations
            SET current_condition = ?,
                last_inspection_date = CASE
                    WHEN last_inspection_date IS NULL OR ? >= last_inspection_date THEN ?
                    ELSE last_inspection_date
                END
            WHERE drain_id = ?
            """;
        executeUpdate(conn, sql, ps -> {
            ps.setString(1, condition.name());
            setNullableDate(ps, 2, inspectionDate);
            setNullableDate(ps, 3, inspectionDate);
            ps.setLong(4, drainId);
        }, "Failed to update condition/inspection date for drain " + drainId);
    }

    public void updateMaintenanceOutcome(java.sql.Connection conn, long drainId,
                                         java.time.LocalDate completedDate, DrainCondition postCondition) {
        String sql = """
            UPDATE drainage_locations
            SET last_maintenance_date = CASE
                    WHEN last_maintenance_date IS NULL OR ? >= last_maintenance_date THEN ?
                    ELSE last_maintenance_date
                END,
                current_condition = COALESCE(?, current_condition)
            WHERE drain_id = ?
            """;
        executeUpdate(conn, sql, ps -> {
            setNullableDate(ps, 1, completedDate);
            setNullableDate(ps, 2, completedDate);
            ps.setString(3, postCondition == null ? null : postCondition.name());
            ps.setLong(4, drainId);
        }, "Failed to update maintenance outcome for drain " + drainId);
    }

    public boolean hasDependentRecords(long drainId) {
        String sql = """
            SELECT (
                (SELECT COUNT(*) FROM inspections WHERE drain_id = ?)
                + (SELECT COUNT(*) FROM maintenance_records WHERE drain_id = ?)
            ) AS dep_count
            """;
        return queryOne(sql, ps -> {
            ps.setLong(1, drainId);
            ps.setLong(2, drainId);
        }, rs -> rs.getLong("dep_count") > 0, "Failed to check dependent records for drain " + drainId)
            .orElse(false);
    }

    public List<DrainageRecord> search(DrainType type, DrainCondition condition,
                                       DataSourceType source, String keyword) {
        StringBuilder sql = new StringBuilder("SELECT * FROM drainage_locations WHERE 1=1");
        List<Object> params = new java.util.ArrayList<>();
        if (type != null) {
            sql.append(" AND drain_type = ?");
            params.add(type.name());
        }
        if (condition != null) {
            sql.append(" AND current_condition = ?");
            params.add(condition.name());
        }
        if (source != null) {
            sql.append(" AND data_source = ?");
            params.add(source.name());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (drain_code LIKE ? OR location_name LIKE ? OR description LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY drain_id");
        return queryList(sql.toString(), ps -> {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
        }, this::mapRow, "Failed to search drainage records");
    }

    private void bindDrain(PreparedStatement ps, DrainageRecord d, boolean forUpdate) throws SQLException {
        int i = 1;
        ps.setString(i++, d.getDrainCode());
        setNullableInt(ps, i++, d.getExternalObjectId());
        ps.setString(i++, d.getDrainType().name());
        setNullableInt(ps, i++, d.getWardNum());
        ps.setString(i++, d.getLocationName());
        ps.setDouble(i++, d.getCentroidLat());
        ps.setDouble(i++, d.getCentroidLon());
        ps.setDouble(i++, d.getComputedLengthMeters());
        setNullableDouble(ps, i++, d.getRawLengthValue());
        ps.setString(i++, d.getGeometryType());
        ps.setString(i++, d.getGeometrySummary());
        ps.setString(i++, d.getCurrentCondition().name());
        setNullableDate(ps, i++, d.getLastInspectionDate());
        setNullableDate(ps, i++, d.getLastMaintenanceDate());
        ps.setString(i++, d.getDescription());
        ps.setString(i++, d.getDataSource().name());
        if (forUpdate) {
            ps.setLong(i, d.getDrainId());
        }
    }

    private DrainageRecord mapRow(ResultSet rs) throws SQLException {
        DrainageRecord d = new DrainageRecord();
        d.setDrainId(rs.getLong("drain_id"));
        d.setDrainCode(rs.getString("drain_code"));
        d.setExternalObjectId(getNullableInt(rs, "external_object_id"));
        d.setDrainType(DrainType.valueOf(rs.getString("drain_type")));
        d.setWardNum(getNullableInt(rs, "ward_num"));
        d.setLocationName(rs.getString("location_name"));
        d.setCentroidLat(rs.getDouble("centroid_lat"));
        d.setCentroidLon(rs.getDouble("centroid_lon"));
        d.setComputedLengthMeters(rs.getDouble("computed_length_m"));
        d.setRawLengthValue(getNullableDouble(rs, "raw_length_val"));
        d.setGeometryType(rs.getString("geometry_type"));
        d.setGeometrySummary(rs.getString("geometry_summary"));
        d.setCurrentCondition(DrainCondition.valueOf(rs.getString("current_condition")));
        d.setLastInspectionDate(getNullableLocalDate(rs, "last_inspection_date"));
        d.setLastMaintenanceDate(getNullableLocalDate(rs, "last_maintenance_date"));
        d.setDescription(rs.getString("description"));
        d.setDataSource(DataSourceType.valueOf(rs.getString("data_source")));
        d.setCreatedAt(getNullableInstant(rs, "created_at"));
        d.setUpdatedAt(getNullableInstant(rs, "updated_at"));
        return d;
    }
}
