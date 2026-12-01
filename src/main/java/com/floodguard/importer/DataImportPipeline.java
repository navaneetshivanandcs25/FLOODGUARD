package com.floodguard.importer;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.dao.FloodIncidentDao;
import com.floodguard.dao.ImportLogDao;
import com.floodguard.dao.WardDao;
import com.floodguard.model.DrainageRecord;
import com.floodguard.model.FloodIncidentRecord;
import com.floodguard.model.ImportLogRecord;
import com.floodguard.model.Ward;
import com.floodguard.model.enums.ImportStatus;
import com.floodguard.util.CsvUtils;
import com.floodguard.util.GeoUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Coordinates extraction, validation, staging into {@code data/processed/}, spatial proximity linking,
 * idempotent MySQL loading, and audit logging into {@code import_logs}.
 */
public class DataImportPipeline {

    private static final Logger log = LoggerFactory.getLogger(DataImportPipeline.class);

    public static final String WARD_POP_CSV = "83390055-d933-420f-82b7-608e139336c2.csv";
    public static final String HH14_CSV = "f00519ff-7932-4c94-ba8f-654978f1a03a.csv";
    public static final String MERGED_DRAIN_KML = "BENGALURU STORMWATER DRAIN MAP.kml";
    public static final List<String> FLOOD_KMLS = List.of(
        "FLOOD PRONE LOCATIONS MAP.kml",
        "BBMP LOW LYING AREAS.kml",
        "MAP OF LOCATIONS VULNERABLE TO FLOODING IN BENGALURU URBAN.kml"
    );

    private final WardDao wardDao;
    private final DrainageDao drainageDao;
    private final FloodIncidentDao floodDao;
    private final ImportLogDao importLogDao;

    public DataImportPipeline(DatabaseConnection db) {
        this.wardDao = new WardDao(db);
        this.drainageDao = new DrainageDao(db);
        this.floodDao = new FloodIncidentDao(db);
        this.importLogDao = new ImportLogDao(db);
    }

    public record PipelineSummary(
        int wardsUpserted,
        int drainsRead,
        int drainsImported,
        int drainsSkippedExisting,
        int drainsQuarantined,
        int floodsRead,
        int floodsImported,
        int floodsDuplicatesSkipped,
        int floodsQuarantined,
        int floodsLinkedToDrains
    ) {
    }

    /**
     * Executes the full Phase 3 pipeline from {@code rawDir} through {@code processedDir} into MySQL.
     */
    public PipelineSummary runAll(Path rawDir, Path processedDir) {
        log.info("Starting FLOODGUARD Phase 3 import from {} -> {}", rawDir, processedDir);

        FloodKmlImporter floodImporter = new FloodKmlImporter();
        Map<Integer, String> wardZones = floodImporter.extractWardZoneMap(rawDir.resolve(FLOOD_KMLS.get(0)));

        // 1. Import & stage BBMP Wards
        WardCensusCsvImporter wardImporter = new WardCensusCsvImporter();
        wardImporter.loadHh14DrainageCsv(rawDir.resolve(HH14_CSV));
        wardImporter.setZoneMappings(wardZones);
        ImportResult<Ward> wardResult = wardImporter.importFromFile(rawDir.resolve(WARD_POP_CSV));
        int wardsAffected = wardDao.upsertBatch(wardResult.getValidRecords());
        saveImportLog(wardResult, wardResult.getValidRecords().size(),
            "Upserted BBMP 198 wards joined with Census 2011 HH-14 drainage percentages");

        // 2. Import & stage Stormwater Drains
        DrainageKmlImporter drainImporter = new DrainageKmlImporter();
        ImportResult<DrainageRecord> drainResult = drainImporter.importFromFile(rawDir.resolve(MERGED_DRAIN_KML));
        Set<String> existingCodes = drainageDao.findAllDrainCodes();

        List<DrainageRecord> newDrains = new ArrayList<>();
        int drainDbDupCount = 0;
        for (DrainageRecord drain : drainResult.getValidRecords()) {
            if (existingCodes.contains(drain.getDrainCode())) {
                drainDbDupCount++;
            } else {
                newDrains.add(drain);
            }
        }
        if (!newDrains.isEmpty()) {
            drainageDao.insertBatch(newDrains);
        }
        saveImportLog(drainResult.getSourceFile(), drainResult.getDatasetType(),
            drainResult.getTotalRead(), newDrains.size(),
            drainResult.getDuplicateCount() + drainDbDupCount, drainResult.getInvalidCount(),
            "Imported merged stormwater drain KML (skipped already-loaded drain codes)");

        // Reload persisted drains so drain_id PKs are populated for FK linking
        List<DrainageRecord> allPersistedDrains = drainageDao.findAll();

        // 3. Import, deduplicate & spatially link Flood Incidents
        floodImporter.resetDeduplicationState();
        List<FloodIncidentRecord> parsedFloods = new ArrayList<>();
        List<ImportResult.QuarantinedItem> allQuarantined = new ArrayList<>(wardResult.getQuarantinedItems());
        allQuarantined.addAll(drainResult.getQuarantinedItems());

        int totalFloodRead = 0;
        int totalFloodDupInFiles = 0;
        int totalFloodInvalid = 0;
        for (String floodFile : FLOOD_KMLS) {
            ImportResult<FloodIncidentRecord> fRes = floodImporter.importFromFile(rawDir.resolve(floodFile));
            totalFloodRead += fRes.getTotalRead();
            totalFloodDupInFiles += fRes.getDuplicateCount();
            totalFloodInvalid += fRes.getInvalidCount();
            parsedFloods.addAll(fRes.getValidRecords());
            allQuarantined.addAll(fRes.getQuarantinedItems());
        }

        // Filter out flood records already present in MySQL (proximity + normalized name)
        List<FloodIncidentRecord> existingFloods = floodDao.findAll();
        List<FloodIncidentRecord> newFloods = new ArrayList<>();
        int floodDbDuplicates = 0;
        for (FloodIncidentRecord candidate : parsedFloods) {
            if (existsInDb(candidate, existingFloods)) {
                floodDbDuplicates++;
            } else {
                newFloods.add(candidate);
            }
        }

        // Link new flood points to nearest drains within 500m and infer missing drain ward_num when unmapped
        java.util.Set<Long> alreadyWardMapped = new java.util.HashSet<>();
        for (DrainageRecord d : allPersistedDrains) {
            if (d.getWardNum() != null) {
                alreadyWardMapped.add(d.getDrainId());
            }
        }
        int linkedCount = new SpatialLinker().linkFloodsToDrains(
            newFloods, allPersistedDrains, drainImporter.getSampledVerticesByDrainCode());

        List<DrainageRecord> drainsNeedingWardUpdate = new ArrayList<>();
        for (DrainageRecord d : allPersistedDrains) {
            if (d.getWardNum() != null && !alreadyWardMapped.contains(d.getDrainId())) {
                drainsNeedingWardUpdate.add(d);
            }
        }
        if (!drainsNeedingWardUpdate.isEmpty()) {
            drainageDao.updateWardLinksBatch(drainsNeedingWardUpdate);
        }
        if (!newFloods.isEmpty()) {
            floodDao.insertBatch(newFloods);
        }

        int totalFloodDuplicates = totalFloodDupInFiles + floodDbDuplicates;
        saveImportLog("3 Flood KML Layers", "FLOOD_KML",
            totalFloodRead, newFloods.size(), totalFloodDuplicates, totalFloodInvalid,
            String.format(Locale.ROOT, "Linked %d/%d new flood points to drains within %.0fm",
                linkedCount, newFloods.size(), SpatialLinker.DEFAULT_LINK_THRESHOLD_METERS));

        // 4. Write reproducible staged CSVs & validation report to data/processed/
        PipelineSummary summary = new PipelineSummary(
            wardsAffected,
            drainResult.getTotalRead(), newDrains.size(), drainDbDupCount, drainResult.getInvalidCount(),
            totalFloodRead, newFloods.size(), totalFloodDuplicates, totalFloodInvalid, linkedCount
        );
        List<FloodIncidentRecord> persistedFloods = floodDao.findAll();
        stageProcessedOutputs(processedDir, wardResult.getValidRecords(), allPersistedDrains,
            persistedFloods, allQuarantined, summary);

        log.info("Phase 3 import finished: {}", summary);
        return summary;
    }

    private static boolean existsInDb(FloodIncidentRecord candidate, List<FloodIncidentRecord> existing) {
        String normName = candidate.getLocationName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        for (FloodIncidentRecord e : existing) {
            double dist = GeoUtils.haversineMeters(
                candidate.getLatitude(), candidate.getLongitude(), e.getLatitude(), e.getLongitude());
            String existingNorm = e.getLocationName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (dist <= 15.0 || (dist <= 50.0 && existingNorm.equals(normName))) {
                return true;
            }
        }
        return false;
    }

    private void saveImportLog(ImportResult<?> res, int importedCount, String notes) {
        saveImportLog(res.getSourceFile(), res.getDatasetType(),
            res.getTotalRead(), importedCount, res.getDuplicateCount(), res.getInvalidCount(), notes);
    }

    private void saveImportLog(String sourceFile, String datasetType, int totalRead, int importedCount,
                               int duplicateCount, int invalidCount, String notes) {
        ImportLogRecord logRec = new ImportLogRecord();
        logRec.setSourceFile(sourceFile);
        logRec.setDatasetType(datasetType);
        logRec.setTotalRead(totalRead);
        logRec.setImportedCount(importedCount);
        logRec.setDuplicateCount(duplicateCount);
        logRec.setInvalidCount(invalidCount);
        logRec.setStatus(invalidCount > 0 ? ImportStatus.PARTIAL : ImportStatus.SUCCESS);
        logRec.setSummaryNotes(notes);
        importLogDao.save(logRec);
    }

    private static void stageProcessedOutputs(Path processedDir,
                                              List<Ward> wards,
                                              List<DrainageRecord> drains,
                                              List<FloodIncidentRecord> floods,
                                              List<ImportResult.QuarantinedItem> quarantined,
                                              PipelineSummary summary) {
        // Wards CSV
        List<List<String>> wardRows = new ArrayList<>();
        for (Ward w : wards) {
            wardRows.add(List.of(
                String.valueOf(w.getWardNum()),
                w.getWardName(),
                nvl(w.getZoneName()),
                String.valueOf(w.getPopulation()),
                nvl(w.getClosedDrainPct()),
                nvl(w.getOpenDrainPct()),
                nvl(w.getNoDrainPct()),
                nvl(w.getAssemblyConstituency()),
                w.getDataSource().name()
            ));
        }
        CsvUtils.writeAll(processedDir.resolve("wards_processed.csv"),
            List.of("ward_num", "ward_name", "zone_name", "population",
                "closed_drain_pct", "open_drain_pct", "no_drain_pct", "assembly_constituency", "data_source"),
            wardRows);

        // Drains CSV
        List<List<String>> drainRows = new ArrayList<>();
        for (DrainageRecord d : drains) {
            drainRows.add(List.of(
                d.getDrainCode(),
                nvl(d.getExternalObjectId()),
                d.getDrainType().name(),
                nvl(d.getWardNum()),
                d.getLocationName(),
                String.format(Locale.ROOT, "%.6f", d.getCentroidLat()),
                String.format(Locale.ROOT, "%.6f", d.getCentroidLon()),
                String.format(Locale.ROOT, "%.2f", d.getComputedLengthMeters()),
                d.getGeometryType(),
                d.getCurrentCondition().name(),
                d.getDataSource().name()
            ));
        }
        CsvUtils.writeAll(processedDir.resolve("drainage_processed.csv"),
            List.of("drain_code", "external_object_id", "drain_type", "ward_num", "location_name",
                "centroid_lat", "centroid_lon", "computed_length_m", "geometry_type",
                "current_condition", "data_source"),
            drainRows);

        // Floods CSV
        List<List<String>> floodRows = new ArrayList<>();
        for (FloodIncidentRecord f : floods) {
            floodRows.add(List.of(
                nvl(f.getExternalId()),
                f.getLocationName(),
                nvl(f.getWardNum()),
                nvl(f.getZoneName()),
                String.format(Locale.ROOT, "%.6f", f.getLatitude()),
                String.format(Locale.ROOT, "%.6f", f.getLongitude()),
                f.getSeverityLevel().name(),
                f.getIncidentCategory().name(),
                nvl(f.getLinkedDrainId()),
                f.getLinkDistanceMeters() == null ? "" : String.format(Locale.ROOT, "%.2f", f.getLinkDistanceMeters()),
                nvl(f.getSourceFile()),
                f.getDataSource().name()
            ));
        }
        CsvUtils.writeAll(processedDir.resolve("flood_incidents_processed.csv"),
            List.of("external_id", "location_name", "ward_num", "zone_name", "latitude", "longitude",
                "severity_level", "incident_category", "linked_drain_id", "link_distance_m",
                "source_file", "data_source"),
            floodRows);

        // Quarantined records CSV
        List<List<String>> qRows = new ArrayList<>();
        for (ImportResult.QuarantinedItem q : quarantined) {
            qRows.add(List.of(q.sourceFile(), q.identifier(), q.reason()));
        }
        CsvUtils.writeAll(processedDir.resolve("quarantined_records.csv"),
            List.of("source_file", "identifier", "reason"), qRows);

        // Markdown Validation Report
        String report = String.format(Locale.ROOT, """
            # FLOODGUARD – Data Import & Validation Report

            - **Generated At**: %s
            - **Raw Source Directory**: `data/raw/` (preserved unmodified)
            - **Provenance Tag**: `PUBLIC_DATASET`

            ## Summary Counts
            | Dataset | Total Read | Valid / Staged | Inserted (New DB Rows) | Duplicates Skipped | Quarantined (Invalid) |
            |---|---:|---:|---:|---:|---:|
            | BBMP Wards (`%s` + `%s`) | %d | %d | %d (upserted) | 0 | 0 |
            | Stormwater Drains (`%s`) | %d | %d | %d | %d | %d |
            | Flood Locations (3 KML Layers) | %d | %d | %d | %d | %d |

            ## Spatial Proximity Linking
            - Threshold radius: **%.0f meters** (WGS84 Haversine distance to drain centroid/sampled vertices)
            - Flood points linked to nearest drain in this run: **%d**

            ## Quarantined Records
            See `quarantined_records.csv` (%d item(s) logged with exact reasons; never silently dropped).
            """,
            LocalDateTime.now(),
            WARD_POP_CSV, HH14_CSV, wards.size(), wards.size(), summary.wardsUpserted(),
            MERGED_DRAIN_KML, summary.drainsRead(), drains.size(), summary.drainsImported(),
            summary.drainsSkippedExisting(), summary.drainsQuarantined(),
            summary.floodsRead(), floods.size(), summary.floodsImported(),
            summary.floodsDuplicatesSkipped(), summary.floodsQuarantined(),
            SpatialLinker.DEFAULT_LINK_THRESHOLD_METERS, summary.floodsLinkedToDrains(),
            quarantined.size()
        );
        try {
            Files.writeString(processedDir.resolve("import_validation_report.md"), report, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            log.warn("Could not write import_validation_report.md: {}", ex.getMessage());
        }
    }

    private static String nvl(Object obj) {
        return obj == null ? "" : obj.toString();
    }
}
