package com.floodguard.dao;

import com.floodguard.model.RiskAssessmentRecord;
import com.floodguard.model.enums.PriorityCategory;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * JDBC DAO for Drainage Priority Score assessments ({@code risk_assessments} table).
 */
public class RiskAssessmentDao extends AbstractJdbcDao implements BaseDao<RiskAssessmentRecord> {

    public RiskAssessmentDao(DatabaseConnection db) {
        super(db);
    }

    @Override
    public Optional<RiskAssessmentRecord> findById(long assessmentId) {
        String sql = "SELECT * FROM risk_assessments WHERE assessment_id = ?";
        return queryOne(sql, ps -> ps.setLong(1, assessmentId), this::mapRow,
            "Failed to find risk assessment " + assessmentId);
    }

    @Override
    public List<RiskAssessmentRecord> findAll() {
        String sql = "SELECT * FROM risk_assessments ORDER BY total_dps DESC, assessed_at DESC";
        return queryList(sql, ps -> {}, this::mapRow, "Failed to list risk assessments");
    }

    public Optional<RiskAssessmentRecord> findLatestByDrainId(long drainId) {
        String sql = "SELECT * FROM v_latest_drain_risk WHERE drain_id = ?";
        return queryOne(sql, ps -> ps.setLong(1, drainId), this::mapRow,
            "Failed to find latest risk assessment for drain " + drainId);
    }

    public List<RiskAssessmentRecord> findAllLatest() {
        String sql = "SELECT * FROM v_latest_drain_risk ORDER BY total_dps DESC, drain_id ASC";
        return queryList(sql, ps -> {}, this::mapRow, "Failed to list latest risk assessments");
    }

    public List<RiskAssessmentRecord> findTopLatest(int limit) {
        String sql = "SELECT * FROM v_latest_drain_risk ORDER BY total_dps DESC, drain_id ASC LIMIT ?";
        return queryList(sql, ps -> ps.setInt(1, Math.max(1, limit)), this::mapRow,
            "Failed to list top latest risk assessments");
    }

    public List<com.floodguard.model.risk.RankedDrainSummary> findLatestRankedSummaries() {
        String sql = """
            SELECT d.drain_id, d.drain_code, d.drain_type, d.ward_num, d.location_name,
                   d.current_condition, d.data_source,
                   r.flood_score_f, r.condition_score_c, r.impact_score_i,
                   r.maintenance_delay_m, r.population_score_p, r.total_dps,
                   r.priority_category, r.is_uninspected, r.explanation_summary, r.assessed_at
            FROM v_latest_drain_risk r
            INNER JOIN drainage_locations d ON d.drain_id = r.drain_id
            ORDER BY r.total_dps DESC, d.drain_id ASC
            """;
        return queryList(sql, ps -> {}, this::mapRankedSummary, "Failed to load ranked drain summaries");
    }

    public List<com.floodguard.model.risk.RankedDrainSummary> findTopRankedSummaries(int limit) {
        String sql = """
            SELECT d.drain_id, d.drain_code, d.drain_type, d.ward_num, d.location_name,
                   d.current_condition, d.data_source,
                   r.flood_score_f, r.condition_score_c, r.impact_score_i,
                   r.maintenance_delay_m, r.population_score_p, r.total_dps,
                   r.priority_category, r.is_uninspected, r.explanation_summary, r.assessed_at
            FROM v_latest_drain_risk r
            INNER JOIN drainage_locations d ON d.drain_id = r.drain_id
            ORDER BY r.total_dps DESC, d.drain_id ASC
            LIMIT ?
            """;
        return queryList(sql, ps -> ps.setInt(1, Math.max(1, limit)), this::mapRankedSummary,
            "Failed to load top ranked drain summaries");
    }

    private com.floodguard.model.risk.RankedDrainSummary mapRankedSummary(ResultSet rs) throws SQLException {
        return new com.floodguard.model.risk.RankedDrainSummary(
            rs.getLong("drain_id"),
            rs.getString("drain_code"),
            com.floodguard.model.enums.DrainType.valueOf(rs.getString("drain_type")),
            getNullableInt(rs, "ward_num"),
            rs.getString("location_name"),
            com.floodguard.model.enums.DrainCondition.valueOf(rs.getString("current_condition")),
            com.floodguard.model.enums.DataSourceType.valueOf(rs.getString("data_source")),
            rs.getDouble("flood_score_f"),
            rs.getDouble("condition_score_c"),
            rs.getDouble("impact_score_i"),
            rs.getDouble("maintenance_delay_m"),
            rs.getDouble("population_score_p"),
            rs.getDouble("total_dps"),
            PriorityCategory.valueOf(rs.getString("priority_category")),
            rs.getBoolean("is_uninspected"),
            rs.getString("explanation_summary"),
            getNullableInstant(rs, "assessed_at")
        );
    }

    public java.util.Map<PriorityCategory, Long> countLatestByPriority() {
        String sql = "SELECT priority_category, COUNT(*) AS cnt FROM v_latest_drain_risk GROUP BY priority_category";
        java.util.Map<PriorityCategory, Long> counts = new java.util.EnumMap<>(PriorityCategory.class);
        for (PriorityCategory cat : PriorityCategory.values()) {
            counts.put(cat, 0L);
        }
        queryList(sql, ps -> {}, rs -> {
            counts.put(PriorityCategory.valueOf(rs.getString("priority_category")), rs.getLong("cnt"));
            return null;
        }, "Failed to count latest risk assessments by priority");
        return counts;
    }

    public int insertBatch(List<RiskAssessmentRecord> records) {
        String sql = """
            INSERT INTO risk_assessments (drain_id, flood_score_f, condition_score_c,
                impact_score_i, maintenance_delay_m, population_score_p, total_dps,
                priority_category, is_uninspected, explanation_summary)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        return executeBatch(sql, records, (ps, r) -> bindAssessment(ps, r, false), 500,
            "Failed to batch insert risk assessments");
    }

    @Override
    public long save(RiskAssessmentRecord rec) {
        String sql = """
            INSERT INTO risk_assessments (drain_id, flood_score_f, condition_score_c,
                impact_score_i, maintenance_delay_m, population_score_p, total_dps,
                priority_category, is_uninspected, explanation_summary)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        long id = executeInsertAndGetKey(sql, ps -> bindAssessment(ps, rec, false),
            "Failed to insert risk assessment for drain " + rec.getDrainId());
        rec.setAssessmentId(id);
        return id;
    }

    @Override
    public boolean update(RiskAssessmentRecord rec) {
        String sql = """
            UPDATE risk_assessments
            SET drain_id = ?, flood_score_f = ?, condition_score_c = ?, impact_score_i = ?,
                maintenance_delay_m = ?, population_score_p = ?, total_dps = ?,
                priority_category = ?, is_uninspected = ?, explanation_summary = ?
            WHERE assessment_id = ?
            """;
        return executeUpdate(sql, ps -> bindAssessment(ps, rec, true),
            "Failed to update risk assessment " + rec.getAssessmentId()) > 0;
    }

    @Override
    public boolean deleteById(long assessmentId) {
        String sql = "DELETE FROM risk_assessments WHERE assessment_id = ?";
        return executeUpdate(sql, ps -> ps.setLong(1, assessmentId),
            "Failed to delete risk assessment " + assessmentId) > 0;
    }

    private void bindAssessment(PreparedStatement ps, RiskAssessmentRecord r, boolean forUpdate) throws SQLException {
        int i = 1;
        ps.setLong(i++, r.getDrainId());
        ps.setDouble(i++, r.getFloodScoreF());
        ps.setDouble(i++, r.getConditionScoreC());
        ps.setDouble(i++, r.getImpactScoreI());
        ps.setDouble(i++, r.getMaintenanceDelayM());
        ps.setDouble(i++, r.getPopulationScoreP());
        ps.setDouble(i++, r.getTotalDps());
        ps.setString(i++, r.getPriorityCategory().name());
        ps.setBoolean(i++, r.isUninspected());
        ps.setString(i++, r.getExplanationSummary());
        if (forUpdate) {
            ps.setLong(i, r.getAssessmentId());
        }
    }

    private RiskAssessmentRecord mapRow(ResultSet rs) throws SQLException {
        RiskAssessmentRecord r = new RiskAssessmentRecord();
        r.setAssessmentId(rs.getLong("assessment_id"));
        r.setDrainId(rs.getLong("drain_id"));
        r.setFloodScoreF(rs.getDouble("flood_score_f"));
        r.setConditionScoreC(rs.getDouble("condition_score_c"));
        r.setImpactScoreI(rs.getDouble("impact_score_i"));
        r.setMaintenanceDelayM(rs.getDouble("maintenance_delay_m"));
        r.setPopulationScoreP(rs.getDouble("population_score_p"));
        r.setTotalDps(rs.getDouble("total_dps"));
        r.setPriorityCategory(PriorityCategory.valueOf(rs.getString("priority_category")));
        r.setUninspected(rs.getBoolean("is_uninspected"));
        r.setExplanationSummary(rs.getString("explanation_summary"));
        r.setAssessedAt(getNullableInstant(rs, "assessed_at"));
        return r;
    }
}
