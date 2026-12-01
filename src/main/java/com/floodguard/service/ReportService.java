package com.floodguard.service;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.FloodIncidentDao;
import com.floodguard.dao.ImportLogDao;
import com.floodguard.dao.InspectionDao;
import com.floodguard.dao.MaintenanceDao;
import com.floodguard.dao.RiskAssessmentDao;
import com.floodguard.dao.WardDao;
import com.floodguard.model.FloodIncidentRecord;
import com.floodguard.model.ImportLogRecord;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.MaintenanceRecordEntity;
import com.floodguard.model.Ward;
import com.floodguard.model.contracts.ReportExportable;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RankedDrainSummary;
import com.floodguard.util.CsvUtils;
import com.floodguard.util.PdfReportExporter;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Generates analytical summaries (high-priority lists, ward-wise risk/flood summaries,
 * inspection/maintenance logs, dataset import logs) and exports CSV and PDF engineering reports.
 */
public class ReportService implements ReportExportable<RankedDrainSummary> {

    public record WardSummaryRow(
        int wardNum,
        String wardName,
        String zoneName,
        int population,
        long floodIncidentCount,
        long mappedDrainCount,
        long highOrCriticalDrainCount
    ) {
    }

    private final WardDao wardDao;
    private final FloodIncidentDao floodDao;
    private final InspectionDao inspectionDao;
    private final MaintenanceDao maintenanceDao;
    private final RiskAssessmentDao riskDao;
    private final ImportLogDao importLogDao;

    public ReportService(DatabaseConnection db) {
        this.wardDao = new WardDao(db);
        this.floodDao = new FloodIncidentDao(db);
        this.inspectionDao = new InspectionDao(db);
        this.maintenanceDao = new MaintenanceDao(db);
        this.riskDao = new RiskAssessmentDao(db);
        this.importLogDao = new ImportLogDao(db);
    }

    public List<RankedDrainSummary> getHighPriorityDrains(double minDps) {
        return riskDao.findLatestRankedSummaries().stream()
            .filter(r -> r.totalDps() >= minDps
                || r.priorityCategory() == PriorityCategory.CRITICAL
                || r.priorityCategory() == PriorityCategory.HIGH)
            .toList();
    }

    public List<WardSummaryRow> getWardSummaries() {
        List<Ward> wards = wardDao.findAll();
        Map<Integer, Long> floodsByWard = new HashMap<>();
        for (FloodIncidentRecord f : floodDao.findAll()) {
            if (f.getWardNum() != null) {
                floodsByWard.merge(f.getWardNum(), 1L, Long::sum);
            }
        }
        Map<Integer, Long> drainsByWard = new HashMap<>();
        Map<Integer, Long> highByWard = new HashMap<>();
        for (RankedDrainSummary r : riskDao.findLatestRankedSummaries()) {
            if (r.wardNum() != null) {
                drainsByWard.merge(r.wardNum(), 1L, Long::sum);
                if (r.priorityCategory() == PriorityCategory.CRITICAL || r.priorityCategory() == PriorityCategory.HIGH) {
                    highByWard.merge(r.wardNum(), 1L, Long::sum);
                }
            }
        }

        List<WardSummaryRow> rows = new ArrayList<>(wards.size());
        for (Ward w : wards) {
            rows.add(new WardSummaryRow(
                w.getWardNum(),
                w.getWardName(),
                w.getZoneName() == null ? "Unassigned" : w.getZoneName(),
                w.getPopulation(),
                floodsByWard.getOrDefault(w.getWardNum(), 0L),
                drainsByWard.getOrDefault(w.getWardNum(), 0L),
                highByWard.getOrDefault(w.getWardNum(), 0L)
            ));
        }
        return rows;
    }

    public List<ImportLogRecord> getImportLogs() {
        return importLogDao.findAll();
    }

    @Override
    public Path exportToCsv(Path outputFile, List<RankedDrainSummary> rows) {
        return exportHighPriorityCsv(outputFile, rows);
    }

    @Override
    public Path exportToPdf(Path outputFile, String reportTitle, List<RankedDrainSummary> rows) {
        List<String> headers = List.of("Drain Code", "Type", "Ward", "Location", "Cond.", "F", "C", "I", "M", "P", "DPS", "Priority");
        List<List<String>> data = rows.stream()
            .map(r -> List.of(
                r.drainCode(),
                r.drainType().name(),
                r.wardNum() == null ? "-" : String.valueOf(r.wardNum()),
                r.locationName(),
                r.currentCondition().name(),
                fmt(r.floodScoreF()),
                fmt(r.conditionScoreC()),
                fmt(r.impactScoreI()),
                fmt(r.maintenanceDelayM()),
                fmt(r.populationScoreP()),
                fmt(r.totalDps()),
                r.priorityCategory().name()
            ))
            .toList();
        return PdfReportExporter.writeTableReport(
            outputFile,
            reportTitle,
            "High-Priority Drainage Maintenance List (" + rows.size() + " drains)",
            headers,
            data
        );
    }

    public Path exportHighPriorityCsv(Path outputFile, List<RankedDrainSummary> rows) {
        List<String> headers = List.of(
            "drain_code", "drain_type", "ward_num", "location_name", "condition",
            "flood_F", "condition_C", "impact_I", "maint_delay_M", "population_P",
            "total_dps", "priority", "uninspected", "data_source", "explanation");
        List<List<String>> data = new ArrayList<>(rows.size());
        for (RankedDrainSummary r : rows) {
            data.add(List.of(
                r.drainCode(),
                r.drainType().name(),
                r.wardNum() == null ? "" : String.valueOf(r.wardNum()),
                r.locationName(),
                r.currentCondition().name(),
                fmt(r.floodScoreF()),
                fmt(r.conditionScoreC()),
                fmt(r.impactScoreI()),
                fmt(r.maintenanceDelayM()),
                fmt(r.populationScoreP()),
                fmt(r.totalDps()),
                r.priorityCategory().name(),
                String.valueOf(r.uninspected()),
                r.dataSource().name(),
                r.explanationSummary()
            ));
        }
        CsvUtils.writeAll(outputFile, headers, data);
        return outputFile;
    }

    public Path exportWardSummaryCsv(Path outputFile, List<WardSummaryRow> rows) {
        List<String> headers = List.of(
            "ward_num", "ward_name", "zone_name", "population",
            "flood_incidents", "mapped_drains", "high_or_critical_drains");
        CsvUtils.writeAll(outputFile, headers, toWardTableRows(rows));
        return outputFile;
    }

    public Path exportWardSummaryPdf(Path outputFile, List<WardSummaryRow> rows) {
        List<String> headers = List.of(
            "Ward #", "Ward Name", "Zone", "Population (2011)",
            "Flood Points", "Mapped Drains", "High / Critical");
        return PdfReportExporter.writeTableReport(
            outputFile,
            "BBMP Ward-Wise Flood & Drainage Summary",
            "Ward-level aggregation across " + rows.size() + " BBMP wards",
            headers,
            toWardTableRows(rows)
        );
    }

    public Path exportInspectionsCsv(Path outputFile) {
        List<InspectionRecord> list = inspectionDao.findAll();
        List<String> headers = List.of(
            "inspection_id", "drain_id", "inspector_name", "inspection_date",
            "blockage_severity", "damage_severity", "overall_condition", "status", "data_source", "remarks");
        List<List<String>> data = new ArrayList<>(list.size());
        for (InspectionRecord i : list) {
            data.add(List.of(
                String.valueOf(i.getInspectionId()),
                String.valueOf(i.getDrainId()),
                i.getInspectorName(),
                i.getInspectionDate() == null ? "" : i.getInspectionDate().toString(),
                i.getBlockageSeverity().name(),
                i.getDamageSeverity().name(),
                i.getOverallCondition().name(),
                i.getStatus().name(),
                i.getDataSource().name(),
                i.getRemarks() == null ? "" : i.getRemarks()
            ));
        }
        CsvUtils.writeAll(outputFile, headers, data);
        return outputFile;
    }

    public Path exportMaintenanceCsv(Path outputFile) {
        List<MaintenanceRecordEntity> list = maintenanceDao.findAll();
        List<String> headers = List.of(
            "maintenance_id", "drain_id", "work_type", "status", "scheduled_date",
            "completed_date", "pre_condition", "post_condition", "cost_estimate", "assigned_team", "data_source");
        List<List<String>> data = new ArrayList<>(list.size());
        for (MaintenanceRecordEntity m : list) {
            data.add(List.of(
                String.valueOf(m.getMaintenanceId()),
                String.valueOf(m.getDrainId()),
                m.getWorkType().name(),
                m.getStatus().name(),
                m.getScheduledDate() == null ? "" : m.getScheduledDate().toString(),
                m.getCompletedDate() == null ? "" : m.getCompletedDate().toString(),
                m.getPreCondition().name(),
                m.getPostCondition() == null ? "" : m.getPostCondition().name(),
                m.getCostEstimate() == null ? "" : m.getCostEstimate().toPlainString(),
                m.getAssignedTeam() == null ? "" : m.getAssignedTeam(),
                m.getDataSource().name()
            ));
        }
        CsvUtils.writeAll(outputFile, headers, data);
        return outputFile;
    }

    private static List<List<String>> toWardTableRows(List<WardSummaryRow> rows) {
        List<List<String>> data = new ArrayList<>(rows.size());
        for (WardSummaryRow r : rows) {
            data.add(List.of(
                String.valueOf(r.wardNum()),
                r.wardName(),
                r.zoneName(),
                String.valueOf(r.population()),
                String.valueOf(r.floodIncidentCount()),
                String.valueOf(r.mappedDrainCount()),
                String.valueOf(r.highOrCriticalDrainCount())
            ));
        }
        return data;
    }

    private static String fmt(double val) {
        return String.format(Locale.ROOT, "%.2f", val);
    }
}
