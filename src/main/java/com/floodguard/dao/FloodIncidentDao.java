package com.floodguard.dao;

import com.floodguard.model.FloodIncidentRecord;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.SeverityLevel;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * JDBC DAO for historical and manual flood incident locations ({@code flood_incidents} table).
 */
public class FloodIncidentDao extends AbstractJdbcDao implements BaseDao<FloodIncidentRecord> {

    public FloodIncidentDao(DatabaseConnection db) {
        super(db);
    }

    @Override
    public Optional<FloodIncidentRecord> findById(long incidentId) {
        String sql = "SELECT * FROM flood_incidents WHERE incident_id = ?";
        return queryOne(sql, ps -> ps.setLong(1, incidentId), this::mapRow,
            "Failed to find flood incident " + incidentId);
    }

    @Override
    public List<FloodIncidentRecord> findAll() {
        String sql = "SELECT * FROM flood_incidents ORDER BY incident_id";
        return queryList(sql, ps -> {}, this::mapRow, "Failed to list flood incidents");
    }

    @Override
    public long save(FloodIncidentRecord incident) {
        String sql = """
            INSERT INTO flood_incidents (external_id, location_name, ward_num, zone_name,
                latitude, longitude, severity_level, incident_category, linked_drain_id,
                link_distance_m, incident_date, source_file, data_source, notes)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        long id = executeInsertAndGetKey(sql, ps -> bindIncident(ps, incident, false),
            "Failed to insert flood incident " + incident.getLocationName());
        incident.setIncidentId(id);
        return id;
    }

    @Override
    public boolean update(FloodIncidentRecord incident) {
        String sql = """
            UPDATE flood_incidents
            SET external_id = ?, location_name = ?, ward_num = ?, zone_name = ?,
                latitude = ?, longitude = ?, severity_level = ?, incident_category = ?,
                linked_drain_id = ?, link_distance_m = ?, incident_date = ?, source_file = ?,
                data_source = ?, notes = ?
            WHERE incident_id = ?
            """;
        return executeUpdate(sql, ps -> bindIncident(ps, incident, true),
            "Failed to update flood incident " + incident.getIncidentId()) > 0;
    }

    @Override
    public boolean deleteById(long incidentId) {
        String sql = "DELETE FROM flood_incidents WHERE incident_id = ?";
        return executeUpdate(sql, ps -> ps.setLong(1, incidentId),
            "Failed to delete flood incident " + incidentId) > 0;
    }

    public int insertBatch(List<FloodIncidentRecord> incidents) {
        String sql = """
            INSERT INTO flood_incidents (external_id, location_name, ward_num, zone_name,
                latitude, longitude, severity_level, incident_category, linked_drain_id,
                link_distance_m, incident_date, source_file, data_source, notes)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        return executeBatch(sql, incidents, (ps, f) -> bindIncident(ps, f, false), 200,
            "Failed to batch insert flood incidents");
    }

    public long countAll() {
        return countRows("flood_incidents", "Failed to count flood incidents");
    }

    public List<FloodIncidentRecord> search(SeverityLevel severity, String zone, String keyword) {
        StringBuilder sql = new StringBuilder("SELECT * FROM flood_incidents WHERE 1=1");
        List<Object> params = new java.util.ArrayList<>();
        if (severity != null) {
            sql.append(" AND severity_level = ?");
            params.add(severity.name());
        }
        if (zone != null && !zone.isBlank()) {
            sql.append(" AND zone_name = ?");
            params.add(zone.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (location_name LIKE ? OR zone_name LIKE ? OR notes LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY incident_id");
        return queryList(sql.toString(), ps -> {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
        }, this::mapRow, "Failed to search flood incidents");
    }

    private void bindIncident(PreparedStatement ps, FloodIncidentRecord f, boolean forUpdate) throws SQLException {
        int i = 1;
        setNullableInt(ps, i++, f.getExternalId());
        ps.setString(i++, f.getLocationName());
        setNullableInt(ps, i++, f.getWardNum());
        ps.setString(i++, f.getZoneName());
        ps.setDouble(i++, f.getLatitude());
        ps.setDouble(i++, f.getLongitude());
        ps.setString(i++, f.getSeverityLevel().name());
        ps.setString(i++, f.getIncidentCategory().name());
        setNullableLong(ps, i++, f.getLinkedDrainId());
        setNullableDouble(ps, i++, f.getLinkDistanceMeters());
        setNullableDate(ps, i++, f.getIncidentDate());
        ps.setString(i++, f.getSourceFile());
        ps.setString(i++, f.getDataSource().name());
        ps.setString(i++, f.getNotes());
        if (forUpdate) {
            ps.setLong(i, f.getIncidentId());
        }
    }

    private FloodIncidentRecord mapRow(ResultSet rs) throws SQLException {
        FloodIncidentRecord f = new FloodIncidentRecord();
        f.setIncidentId(rs.getLong("incident_id"));
        f.setExternalId(getNullableInt(rs, "external_id"));
        f.setLocationName(rs.getString("location_name"));
        f.setWardNum(getNullableInt(rs, "ward_num"));
        f.setZoneName(rs.getString("zone_name"));
        f.setLatitude(rs.getDouble("latitude"));
        f.setLongitude(rs.getDouble("longitude"));
        f.setSeverityLevel(SeverityLevel.valueOf(rs.getString("severity_level")));
        f.setIncidentCategory(IncidentCategory.valueOf(rs.getString("incident_category")));
        f.setLinkedDrainId(getNullableLong(rs, "linked_drain_id"));
        f.setLinkDistanceMeters(getNullableDouble(rs, "link_distance_m"));
        f.setIncidentDate(getNullableLocalDate(rs, "incident_date"));
        f.setSourceFile(rs.getString("source_file"));
        f.setDataSource(DataSourceType.valueOf(rs.getString("data_source")));
        f.setNotes(rs.getString("notes"));
        f.setCreatedAt(getNullableInstant(rs, "created_at"));
        return f;
    }
}
