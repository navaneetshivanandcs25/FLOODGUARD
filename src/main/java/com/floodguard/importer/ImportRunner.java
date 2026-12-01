package com.floodguard.importer;

import com.floodguard.dao.DatabaseConnection;

import java.nio.file.Path;

/**
 * CLI runner to execute the Phase 3 public dataset import pipeline into {@code data/processed/} and MySQL.
 */
public final class ImportRunner {

    private ImportRunner() {
    }

    public static void main(String[] args) {
        Path rawDir = Path.of(args.length > 0 ? args[0] : "data/raw");
        Path processedDir = Path.of(args.length > 1 ? args[1] : "data/processed");

        DatabaseConnection db = new DatabaseConnection();
        DataImportPipeline pipeline = new DataImportPipeline(db);
        DataImportPipeline.PipelineSummary summary = pipeline.runAll(rawDir, processedDir);

        System.out.println("=== FLOODGUARD Phase 3 Import Summary ===");
        System.out.println("Wards upserted:            " + summary.wardsUpserted());
        System.out.println("Drains read:               " + summary.drainsRead());
        System.out.println("Drains inserted (new):     " + summary.drainsImported());
        System.out.println("Drains skipped (existing): " + summary.drainsSkippedExisting());
        System.out.println("Drains quarantined:        " + summary.drainsQuarantined());
        System.out.println("Flood points read:         " + summary.floodsRead());
        System.out.println("Flood points inserted:     " + summary.floodsImported());
        System.out.println("Flood duplicates skipped:  " + summary.floodsDuplicatesSkipped());
        System.out.println("Flood points quarantined:  " + summary.floodsQuarantined());
        System.out.println("Flood points linked:       " + summary.floodsLinkedToDrains());
    }
}
