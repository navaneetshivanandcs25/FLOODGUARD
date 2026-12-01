package com.floodguard.model.contracts;

import com.floodguard.importer.ImportResult;

import java.nio.file.Path;

/**
 * Contract for dataset importers that parse external files into validated domain records.
 *
 * @param <T> imported record type
 */
public interface DataImportable<T> {

    ImportResult<T> importFromFile(Path path);
}
