package com.floodguard.dao;

import com.floodguard.model.Ward;
import com.floodguard.model.enums.DataSourceType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * JDBC DAO for BBMP municipal wards ({@code wards} table).
 */
public class WardDao extends AbstractJdbcDao implements BaseDao<Ward> {

    public WardDao(DatabaseConnection db) {
        super(db);
    }

    @Override
    public Optional<Ward> findById(long wardNum) {
        String sql = "SELECT * FROM wards WHERE ward_num = ?";
        return queryOne(sql, ps -> ps.setInt(1, (int) wardNum), this::mapRow,
            "Failed to find ward " + wardNum);
    }

    @Override
    public List<Ward> findAll() {
        String sql = "SELECT * FROM wards ORDER BY ward_num";
        return queryList(sql, ps -> {}, this::mapRow, "Failed to list wards");
    }

    @Override
    public long save(Ward ward) {
        String sql = """
            INSERT INTO wards (ward_num, ward_name, zone_name, population, male_population,
                female_population, closed_drain_pct, open_drain_pct, no_drain_pct,
                assembly_constituency, data_source)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        executeUpdate(sql, ps -> bindWard(ps, ward, false), "Failed to insert ward " + ward.getWardNum());
        return ward.getWardNum();
    }

    @Override
    public boolean update(Ward ward) {
        String sql = """
            UPDATE wards
            SET ward_name = ?, zone_name = ?, population = ?, male_population = ?,
                female_population = ?, closed_drain_pct = ?, open_drain_pct = ?,
                no_drain_pct = ?, assembly_constituency = ?, data_source = ?
            WHERE ward_num = ?
            """;
        return executeUpdate(sql, ps -> bindWard(ps, ward, true), "Failed to update ward " + ward.getWardNum()) > 0;
    }

    @Override
    public boolean deleteById(long wardNum) {
        String sql = "DELETE FROM wards WHERE ward_num = ?";
        return executeUpdate(sql, ps -> ps.setInt(1, (int) wardNum), "Failed to delete ward " + wardNum) > 0;
    }

    public int upsertBatch(List<Ward> wards) {
        String sql = """
            INSERT INTO wards (ward_num, ward_name, zone_name, population, male_population,
                female_population, closed_drain_pct, open_drain_pct, no_drain_pct,
                assembly_constituency, data_source)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                ward_name = VALUES(ward_name),
                zone_name = COALESCE(VALUES(zone_name), zone_name),
                population = VALUES(population),
                male_population = VALUES(male_population),
                female_population = VALUES(female_population),
                closed_drain_pct = VALUES(closed_drain_pct),
                open_drain_pct = VALUES(open_drain_pct),
                no_drain_pct = VALUES(no_drain_pct),
                assembly_constituency = VALUES(assembly_constituency),
                data_source = VALUES(data_source)
            """;
        return executeBatch(sql, wards, (ps, w) -> bindWard(ps, w, false), 200, "Failed to batch upsert wards");
    }

    public long countAll() {
        return countRows("wards", "Failed to count wards");
    }

    private void bindWard(java.sql.PreparedStatement ps, Ward ward, boolean forUpdate) throws SQLException {
        int i = 1;
        if (!forUpdate) {
            ps.setInt(i++, ward.getWardNum());
        }
        ps.setString(i++, ward.getWardName());
        ps.setString(i++, ward.getZoneName());
        ps.setInt(i++, ward.getPopulation());
        setNullableInt(ps, i++, ward.getMalePopulation());
        setNullableInt(ps, i++, ward.getFemalePopulation());
        setNullableDecimal(ps, i++, ward.getClosedDrainPct());
        setNullableDecimal(ps, i++, ward.getOpenDrainPct());
        setNullableDecimal(ps, i++, ward.getNoDrainPct());
        ps.setString(i++, ward.getAssemblyConstituency());
        ps.setString(i++, ward.getDataSource().name());
        if (forUpdate) {
            ps.setInt(i, ward.getWardNum());
        }
    }

    private Ward mapRow(ResultSet rs) throws SQLException {
        Ward w = new Ward();
        w.setWardNum(rs.getInt("ward_num"));
        w.setWardName(rs.getString("ward_name"));
        w.setZoneName(rs.getString("zone_name"));
        w.setPopulation(rs.getInt("population"));
        w.setMalePopulation(getNullableInt(rs, "male_population"));
        w.setFemalePopulation(getNullableInt(rs, "female_population"));
        w.setClosedDrainPct(rs.getBigDecimal("closed_drain_pct"));
        w.setOpenDrainPct(rs.getBigDecimal("open_drain_pct"));
        w.setNoDrainPct(rs.getBigDecimal("no_drain_pct"));
        w.setAssemblyConstituency(rs.getString("assembly_constituency"));
        w.setDataSource(DataSourceType.valueOf(rs.getString("data_source")));
        return w;
    }
}
