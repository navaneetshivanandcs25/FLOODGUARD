package com.floodguard.service;

import com.floodguard.app.AppConfig;
import com.floodguard.app.AppExecutor;
import com.floodguard.dao.DatabaseConnection;
import com.floodguard.exception.DatabaseException;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RankedDrainSummary;
import com.floodguard.model.risk.RiskBreakdown;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests verifying Phase 7 PDF export (OpenPDF), PriorityQueue top-K selection,
 * managed AppExecutor lifecycle, and graceful DatabaseException handling.
 */
class IntegrationAndAdvancedJavaTest {

    @TempDir
    Path tempDir;

    @Test
    void testPdfReportExportsAreGeneratedWithValidHeader() throws Exception {
        DatabaseConnection db = new DatabaseConnection();
        ReportService reportService = new ReportService(db);

        List<RankedDrainSummary> highDrains = reportService.getHighPriorityDrains(55.0);
        Path highPdf = reportService.exportToPdf(
            tempDir.resolve("high_priority.pdf"), "High Priority Drains", highDrains);
        assertTrue(Files.exists(highPdf));
        byte[] bytes = Files.readAllBytes(highPdf);
        assertTrue(bytes.length > 500);
        assertEquals("%PDF-", new String(bytes, 0, 5));

        List<ReportService.WardSummaryRow> wards = reportService.getWardSummaries();
        Path wardPdf = reportService.exportWardSummaryPdf(tempDir.resolve("wards.pdf"), wards);
        assertTrue(Files.exists(wardPdf));
        assertTrue(Files.size(wardPdf) > 1000);
    }

    @Test
    void testPriorityQueueTopKMatchesSortedOrder() {
        PriorityRankingService service = new PriorityRankingService(new DatabaseConnection());
        List<RiskBreakdown> sample = List.of(
            dummyBreakdown(1L, "D1", 42.0),
            dummyBreakdown(2L, "D2", 81.5),
            dummyBreakdown(3L, "D3", 64.0),
            dummyBreakdown(4L, "D4", 91.2),
            dummyBreakdown(5L, "D5", 55.5)
        );

        List<RiskBreakdown> top3 = service.topKWithPriorityQueue(sample, 3);
        assertEquals(3, top3.size());
        assertEquals("D4", top3.get(0).drainCode());
        assertEquals("D2", top3.get(1).drainCode());
        assertEquals("D3", top3.get(2).drainCode());
    }

    @Test
    void testAppExecutorAndGracefulDatabaseFailureHandling() throws Exception {
        AppExecutor executor = new AppExecutor();
        CountDownLatch latch = new CountDownLatch(1);
        executor.submit(latch::countDown);
        assertTrue(latch.await(3, TimeUnit.SECONDS));
        executor.shutdown();
        assertTrue(executor.isShutdown());

        // Missing config file or unreachable port throws clean DatabaseException (never raw SQL crash)
        Path badProps = tempDir.resolve("bad_db.properties");
        Properties props = new Properties();
        props.setProperty("db.url", "jdbc:mysql://localhost:33999/nonexistent_db?connectTimeout=500");
        props.setProperty("db.user", "bad_user");
        props.setProperty("db.password", "bad_pass");
        try (var out = Files.newOutputStream(badProps)) {
            props.store(out, null);
        }
        DatabaseConnection badDb = new DatabaseConnection(AppConfig.load(badProps));
        assertThrows(DatabaseException.class, badDb::testConnection);
    }

    private static RiskBreakdown dummyBreakdown(long id, String code, double dps) {
        return new RiskBreakdown(id, code, dps, dps, dps, dps, dps,
            dps * 0.3, dps * 0.25, dps * 0.2, dps * 0.15, dps * 0.1,
            dps, PriorityCategory.HIGH, false, false, false, 1, "test");
    }
}
