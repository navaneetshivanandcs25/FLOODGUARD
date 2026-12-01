package com.floodguard.service;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.dao.FloodIncidentDao;
import com.floodguard.dao.InspectionDao;
import com.floodguard.dao.MaintenanceDao;
import com.floodguard.dao.RiskAssessmentDao;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.MaintenanceStatus;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RankedDrainSummary;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Aggregates live KPI totals, chart distributions, recent inspections, and top priority drains
 * for the JavaFX Dashboard module without exposing SQL to UI controllers.
 */
public class DashboardService {

    public record DashboardSnapshot(
        long totalDrains,
        long totalFloods,
        long drainsNeedingInspection,
        long highOrCriticalDrains,
        Map<PriorityCategory, Long> priorityDistribution,
        Map<DrainCondition, Long> conditionDistribution,
        Map<MaintenanceStatus, Long> maintenanceDistribution,
        List<RankedDrainSummary> topPriorityDrains,
        List<InspectionRecord> recentInspections
    ) {
    }

    private final DrainageDao drainageDao;
    private final FloodIncidentDao floodDao;
    private final InspectionDao inspectionDao;
    private final MaintenanceDao maintenanceDao;
    private final RiskAssessmentDao riskDao;

    public DashboardService(DatabaseConnection db) {
        this.drainageDao = new DrainageDao(db);
        this.floodDao = new FloodIncidentDao(db);
        this.inspectionDao = new InspectionDao(db);
        this.maintenanceDao = new MaintenanceDao(db);
        this.riskDao = new RiskAssessmentDao(db);
    }

    public DashboardSnapshot loadSnapshot() {
        long totalDrains = drainageDao.countAll();
        long totalFloods = floodDao.countAll();
        long needingInspection = drainageDao.countNeedingInspection(LocalDate.now());
        Map<PriorityCategory, Long> priorityDist = riskDao.countLatestByPriority();
        long highOrCritical = priorityDist.getOrDefault(PriorityCategory.CRITICAL, 0L)
            + priorityDist.getOrDefault(PriorityCategory.HIGH, 0L);

        Map<DrainCondition, Long> conditionDist = drainageDao.countByCondition();
        Map<MaintenanceStatus, Long> maintDist = maintenanceDao.countByStatus();
        List<RankedDrainSummary> topDrains = riskDao.findTopRankedSummaries(10);
        List<InspectionRecord> recentInspections = inspectionDao.findRecent(10);

        return new DashboardSnapshot(
            totalDrains,
            totalFloods,
            needingInspection,
            highOrCritical,
            priorityDist,
            conditionDist,
            maintDist,
            topDrains,
            recentInspections
        );
    }
}
