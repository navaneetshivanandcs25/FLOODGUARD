package com.floodguard.model.contracts;

import java.nio.file.Path;
import java.util.List;

/**
 * Generic contract for exporting domain summaries or analytical datasets to CSV and PDF formats.
 *
 * @param <T> row or record type being exported
 */
public interface ReportExportable<T> {

    Path exportToCsv(Path outputFile, List<T> rows);

    Path exportToPdf(Path outputFile, String reportTitle, List<T> rows);
}
