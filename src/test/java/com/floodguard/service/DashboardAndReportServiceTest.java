package com.floodguard.service;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.RiskAssessmentDao;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RankedDrainSummary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests verifying Phase 6 Dashboard KPI aggregation, joined ranked queries,
 * and CSV report generation against live MySQL data.
 */
class DashboardAndReportServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void testDashboardSnapshotAndRankedJoinQueries() {
        DatabaseConnection db = new DatabaseConnection();
        DashboardService dashboardService = new DashboardService(db);
        DashboardService.DashboardSnapshot snap = dashboardService.loadSnapshot();

        assertEquals(6839L, snap.totalDrains());
        assertEquals(390L, snap.totalFloods());
        assertEquals(20L, snap.priorityDistribution().getOrDefault(PriorityCategory.HIGH, 0L));
        assertEquals(10, snap.topPriorityDrains().size());
        assertTrue(snap.topPriorityDrains().get(0).totalDps() >= snap.topPriorityDrains().get(9).totalDps());

        List<RankedDrainSummary> allRanked = new RiskAssessmentDao(db).findLatestRankedSummaries();
        assertEquals(6839, allRanked.size());
    }

    @Test
    void testReportServiceGeneratesCsvExports() throws Exception {
        DatabaseConnection db = new DatabaseConnection();
        ReportService reportService = new ReportService(db);

        List<RankedDrainSummary> highDrains = reportService.getHighPriorityDrains(55.0);
        assertEquals(20, highDrains.size());

        Path highCsv = reportService.exportHighPriorityCsv(tempDir.resolve("high.csv"), highDrains);
        assertTrue(Files.exists(highCsv));
        assertTrue(Files.readAllLines(highCsv).size() == 21);

        List<ReportService.WardSummaryRow> wards = reportService.getWardSummaries();
        assertEquals(198, wards.size());
        Path wardCsv = reportService.exportWardSummaryCsv(tempDir.resolve("wards.csv"), wards);
        assertTrue(Files.exists(wardCsv));
        assertEquals(199, Files.readAllLines(wardCsv).size());
    }
}
