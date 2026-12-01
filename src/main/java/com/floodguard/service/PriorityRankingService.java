package com.floodguard.service;

import com.floodguard.app.RiskConfig;
import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.dao.FloodIncidentDao;
import com.floodguard.dao.InspectionDao;
import com.floodguard.dao.MaintenanceDao;
import com.floodguard.dao.RiskAssessmentDao;
import com.floodguard.dao.WardDao;
import com.floodguard.exception.EntityNotFoundException;
import com.floodguard.model.DrainageRecord;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.RiskAssessmentRecord;
import com.floodguard.model.Ward;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.domain.FloodIncident;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RiskBreakdown;
import com.floodguard.model.risk.RiskContext;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Coordinates bulk context loading, single/batch DPS scoring via {@link RiskAssessmentEngine},
 * MySQL persistence, and ranked priority queries.
 */
public class PriorityRankingService {

    private final RiskAssessmentEngine engine;
    private final WardDao wardDao;
    private final DrainageDao drainageDao;
    private final FloodIncidentDao floodDao;
    private final InspectionDao inspectionDao;
    private final MaintenanceDao maintenanceDao;
    private final RiskAssessmentDao riskDao;

    public PriorityRankingService(DatabaseConnection db) {
        this(db, new RiskAssessmentEngine(RiskConfig.defaults()));
    }

    public PriorityRankingService(DatabaseConnection db, RiskAssessmentEngine engine) {
        this.engine = Objects.requireNonNull(engine);
        this.wardDao = new WardDao(db);
        this.drainageDao = new DrainageDao(db);
        this.floodDao = new FloodIncidentDao(db);
        this.inspectionDao = new InspectionDao(db);
        this.maintenanceDao = new MaintenanceDao(db);
        this.riskDao = new RiskAssessmentDao(db);
    }

    /**
     * Scores a single drain against live MySQL context and persists a new {@code risk_assessments} row.
     */
    public RiskBreakdown assessAndSaveDrain(long drainId, LocalDate asOfDate) {
        DrainageRecord rec = drainageDao.findById(drainId)
            .orElseThrow(() -> new EntityNotFoundException("Drain not found with ID: " + drainId));
        Drainage drain = Drainage.fromRecord(rec);
        LocalDate effectiveDate = asOfDate == null ? LocalDate.now() : asOfDate;

        Ward ward = drain.getWardNum() == null ? null : wardDao.findById(drain.getWardNum()).orElse(null);
        List<FloodIncident> floods = floodDao.findAll().stream().map(FloodIncident::fromRecord).toList();
        InspectionRecord latestInsp = inspectionDao.findLatestCompletedByDrainId(drainId).orElse(null);
        boolean overdueMaint = maintenanceDao.findOverduePendingDrainIds(effectiveDate).contains(drainId);

        RiskBreakdown breakdown = engine.evaluate(drain,
            new RiskContext(ward, floods, latestInsp, overdueMaint, effectiveDate));
        riskDao.save(breakdown.toRecord());
        return breakdown;
    }

    /**
     * Evaluates and persists DPS assessments for all registered drains in bulk and returns sorted breakdowns.
     */
    public List<RiskBreakdown> assessAndSaveAll(LocalDate asOfDate) {
        LocalDate effectiveDate = asOfDate == null ? LocalDate.now() : asOfDate;
        List<RiskBreakdown> breakdowns = evaluateAllWithoutSaving(effectiveDate);
        List<RiskAssessmentRecord> records = breakdowns.stream()
            .map(RiskBreakdown::toRecord)
            .toList();
        riskDao.insertBatch(records);
        return breakdowns;
    }

    /**
     * Computes ranked breakdowns for all registered drains in memory without writing to the database.
     */
    public List<RiskBreakdown> evaluateAllWithoutSaving(LocalDate asOfDate) {
        LocalDate effectiveDate = asOfDate == null ? LocalDate.now() : asOfDate;

        Map<Integer, Ward> wardsByNum = new HashMap<>();
        for (Ward w : wardDao.findAll()) {
            wardsByNum.put(w.getWardNum(), w);
        }
        List<FloodIncident> floods = floodDao.findAll().stream().map(FloodIncident::fromRecord).toList();
        Map<Long, InspectionRecord> latestInspections = inspectionDao.findLatestCompletedPerDrain();
        Set<Long> overdueDrainIds = maintenanceDao.findOverduePendingDrainIds(effectiveDate);

        List<Drainage> drains = drainageDao.findAll().stream().map(Drainage::fromRecord).toList();
        List<RiskBreakdown> results = new ArrayList<>(drains.size());
        for (Drainage drain : drains) {
            Ward ward = drain.getWardNum() == null ? null : wardsByNum.get(drain.getWardNum());
            RiskContext ctx = new RiskContext(
                ward,
                floods,
                latestInspections.get(drain.getId()),
                overdueDrainIds.contains(drain.getId()),
                effectiveDate
            );
            results.add(engine.evaluate(drain, ctx));
        }

        results.sort(Comparator.comparingDouble(RiskBreakdown::totalDps).reversed()
            .thenComparingLong(RiskBreakdown::drainId));
        return results;
    }

    public List<RiskAssessmentRecord> getRankedLatestAssessments() {
        return riskDao.findAllLatest();
    }

    public List<com.floodguard.model.risk.RankedDrainSummary> getLatestRankedSummaries() {
        return riskDao.findLatestRankedSummaries();
    }

    public List<RiskAssessmentRecord> getTopPriorityAssessments(int limit) {
        return riskDao.findTopLatest(limit);
    }

    public Optional<RiskAssessmentRecord> getLatestForDrain(long drainId) {
        return riskDao.findLatestByDrainId(drainId);
    }

    public Map<PriorityCategory, Long> getPriorityDistribution() {
        return riskDao.countLatestByPriority();
    }

    /**
     * Extracts the top-k highest priority drains in O(N log k) time using a bounded min-heap {@link java.util.PriorityQueue}.
     */
    public List<RiskBreakdown> topKWithPriorityQueue(List<RiskBreakdown> all, int k) {
        if (all == null || all.isEmpty() || k <= 0) {
            return List.of();
        }
        Comparator<RiskBreakdown> minFirst = Comparator.comparingDouble(RiskBreakdown::totalDps)
            .thenComparing(Comparator.comparingLong(RiskBreakdown::drainId).reversed());
        java.util.PriorityQueue<RiskBreakdown> heap = new java.util.PriorityQueue<>(k + 1, minFirst);
        for (RiskBreakdown item : all) {
            heap.offer(item);
            if (heap.size() > k) {
                heap.poll();
            }
        }
        List<RiskBreakdown> result = new ArrayList<>(heap);
        result.sort(Comparator.comparingDouble(RiskBreakdown::totalDps).reversed()
            .thenComparingLong(RiskBreakdown::drainId));
        return result;
    }
}
