package com.floodguard.app;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.RiskAssessmentDao;
import com.floodguard.dao.WardDao;
import com.floodguard.importer.DataImportPipeline;
import com.floodguard.service.DashboardService;
import com.floodguard.service.DrainageService;
import com.floodguard.service.FloodIncidentService;
import com.floodguard.service.InspectionService;
import com.floodguard.service.MaintenanceService;
import com.floodguard.service.PriorityRankingService;
import com.floodguard.service.ReportService;

/**
 * Shared service registry injected into JavaFX views/controllers so UI classes stay decoupled from JDBC.
 */
public final class AppServices {

    private final AppExecutor executor;
    private final DatabaseConnection db;
    private final DashboardService dashboardService;
    private final DrainageService drainageService;
    private final FloodIncidentService floodIncidentService;
    private final InspectionService inspectionService;
    private final MaintenanceService maintenanceService;
    private final PriorityRankingService priorityRankingService;
    private final ReportService reportService;
    private final DataImportPipeline dataImportPipeline;
    private final RiskAssessmentDao riskAssessmentDao;
    private final WardDao wardDao;

    public AppServices() {
        this.executor = new AppExecutor();
        this.db = new DatabaseConnection();
        this.dashboardService = new DashboardService(db);
        this.drainageService = new DrainageService(db);
        this.floodIncidentService = new FloodIncidentService(db);
        this.inspectionService = new InspectionService(db);
        this.maintenanceService = new MaintenanceService(db);
        this.priorityRankingService = new PriorityRankingService(db);
        this.reportService = new ReportService(db);
        this.dataImportPipeline = new DataImportPipeline(db);
        this.riskAssessmentDao = new RiskAssessmentDao(db);
        this.wardDao = new WardDao(db);
    }

    public AppExecutor getExecutor() {
        return executor;
    }

    public DataImportPipeline getDataImportPipeline() {
        return dataImportPipeline;
    }

    public DatabaseConnection getDb() {
        return db;
    }

    public DashboardService getDashboardService() {
        return dashboardService;
    }

    public DrainageService getDrainageService() {
        return drainageService;
    }

    public FloodIncidentService getFloodIncidentService() {
        return floodIncidentService;
    }

    public InspectionService getInspectionService() {
        return inspectionService;
    }

    public MaintenanceService getMaintenanceService() {
        return maintenanceService;
    }

    public PriorityRankingService getPriorityRankingService() {
        return priorityRankingService;
    }

    public ReportService getReportService() {
        return reportService;
    }

    public RiskAssessmentDao getRiskAssessmentDao() {
        return riskAssessmentDao;
    }

    public WardDao getWardDao() {
        return wardDao;
    }
}
