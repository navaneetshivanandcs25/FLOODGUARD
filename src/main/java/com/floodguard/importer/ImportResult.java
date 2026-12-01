package com.floodguard.importer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Generic container capturing imported records alongside quarantined invalid entries and duplicate counts.
 *
 * @param <T> imported record type
 */
public final class ImportResult<T> {

    public record QuarantinedItem(String sourceFile, String identifier, String reason) {
    }

    private final String sourceFile;
    private final String datasetType;
    private final List<T> validRecords = new ArrayList<>();
    private final List<QuarantinedItem> quarantinedItems = new ArrayList<>();
    private int totalRead;
    private int duplicateCount;

    public ImportResult(String sourceFile, String datasetType) {
        this.sourceFile = sourceFile;
        this.datasetType = datasetType;
    }

    public void incrementTotalRead() {
        totalRead++;
    }

    public void addValid(T record) {
        validRecords.add(record);
    }

    public void incrementDuplicate() {
        duplicateCount++;
    }

    public void addQuarantined(String identifier, String reason) {
        quarantinedItems.add(new QuarantinedItem(sourceFile, identifier, reason));
    }

    public String getSourceFile() {
        return sourceFile;
    }

    public String getDatasetType() {
        return datasetType;
    }

    public List<T> getValidRecords() {
        return Collections.unmodifiableList(validRecords);
    }

    public List<QuarantinedItem> getQuarantinedItems() {
        return Collections.unmodifiableList(quarantinedItems);
    }

    public int getTotalRead() {
        return totalRead;
    }

    public int getDuplicateCount() {
        return duplicateCount;
    }

    public int getInvalidCount() {
        return quarantinedItems.size();
    }
}
