package com.floodguard.service;

import com.floodguard.app.RiskConfig;
import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.dao.FloodIncidentDao;
import com.floodguard.dao.InspectionDao;
import com.floodguard.dao.MaintenanceDao;
import com.floodguard.dao.WardDao;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.Ward;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.domain.FloodIncident;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RiskBreakdown;
import com.floodguard.model.risk.RiskContext;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * CLI runner to score all drains in {@code floodguard_db}, summarize priority distribution,
 * print top-10 ranked drains, and execute weight sensitivity analysis.
 */
public final class RiskBatchRunner {

    private RiskBatchRunner() {
    }

    public static void main(String[] args) {
        DatabaseConnection db = new DatabaseConnection();
        PriorityRankingService rankingService = new PriorityRankingService(db);
        LocalDate today = LocalDate.now();

        List<RiskBreakdown> ranked = rankingService.assessAndSaveAll(today);
        Map<PriorityCategory, Long> distribution = rankingService.getPriorityDistribution();

        System.out.println("=== FLOODGUARD Phase 5 Risk Assessment Batch Summary ===");
        System.out.println("Total drains assessed: " + ranked.size());
        System.out.println("Priority distribution: " + distribution);
        System.out.println("\nTop 10 Priority Drains:");
        for (int i = 0; i < Math.min(10, ranked.size()); i++) {
            RiskBreakdown b = ranked.get(i);
            System.out.printf(Locale.ROOT, "#%d %s | DPS=%.2f (%s) | F=%.1f C=%.1f I=%.1f M=%.1f P=%.1f | floods=%d%n",
                i + 1, b.drainCode(), b.totalDps(), b.priorityCategory(),
                b.floodScoreF(), b.conditionScoreC(), b.impactScoreI(),
                b.maintenanceDelayM(), b.populationScoreP(), b.nearbyFloodCount());
        }

        // Sensitivity analysis over all drains using the loaded context
        Map<Integer, Ward> wardsByNum = new HashMap<>();
        for (Ward w : new WardDao(db).findAll()) {
            wardsByNum.put(w.getWardNum(), w);
        }
        List<FloodIncident> floods = new FloodIncidentDao(db).findAll().stream().map(FloodIncident::fromRecord).toList();
        Map<Long, InspectionRecord> latestInsp = new InspectionDao(db).findLatestCompletedPerDrain();
        Set<Long> overdue = new MaintenanceDao(db).findOverduePendingDrainIds(today);
        List<RiskSensitivityAnalyzer.DrainScenario> scenarios = new ArrayList<>();
        for (var rec : new DrainageDao(db).findAll()) {
            Drainage d = Drainage.fromRecord(rec);
            Ward w = d.getWardNum() == null ? null : wardsByNum.get(d.getWardNum());
            scenarios.add(new RiskSensitivityAnalyzer.DrainScenario(
                d, new RiskContext(w, floods, latestInsp.get(d.getId()), overdue.contains(d.getId()), today)));
        }

        System.out.println("\n=== Sensitivity Analysis (+/-0.10 Weight Perturbation, Top-50 Overlap) ===");
        for (var s : RiskSensitivityAnalyzer.analyze(scenarios, RiskConfig.defaults(), 0.10, 50)) {
            System.out.printf(Locale.ROOT, "%-20s | Top-50 Overlap: %5.1f%% | Mean Rank Shift: %6.2f | Spearman: %.4f%n",
                s.scenarioLabel(), s.topNOverlapPct(), s.meanAbsoluteRankShift(), s.spearmanCorrelation());
        }
    }
}
