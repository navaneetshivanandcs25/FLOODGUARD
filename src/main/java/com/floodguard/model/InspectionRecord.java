package com.floodguard.model;

import com.floodguard.exception.ValidationException;
import com.floodguard.model.contracts.Validatable;
import com.floodguard.model.enums.BlockageSeverity;
import com.floodguard.model.enums.DamageSeverity;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.InspectionStatus;
import com.floodguard.util.ValidationUtils;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence and domain entity representing a drain field inspection record in {@code inspections}.
 */
public class InspectionRecord implements Validatable {

    private long inspectionId;
    private long drainId;
    private String inspectorName;
    private LocalDate inspectionDate;
    private BlockageSeverity blockageSeverity;
    private DamageSeverity damageSeverity;
    private DrainCondition overallCondition;
    private InspectionStatus status = InspectionStatus.COMPLETED;
    private String remarks;
    private DataSourceType dataSource = DataSourceType.MANUAL_ENTRY;
    private Instant createdAt;

    public long getInspectionId() {
        return inspectionId;
    }

    public void setInspectionId(long inspectionId) {
        this.inspectionId = inspectionId;
    }

    public long getDrainId() {
        return drainId;
    }

    public void setDrainId(long drainId) {
        this.drainId = drainId;
    }

    public String getInspectorName() {
        return inspectorName;
    }

    public void setInspectorName(String inspectorName) {
        this.inspectorName = inspectorName;
    }

    public LocalDate getInspectionDate() {
        return inspectionDate;
    }

    public void setInspectionDate(LocalDate inspectionDate) {
        this.inspectionDate = inspectionDate;
    }

    public BlockageSeverity getBlockageSeverity() {
        return blockageSeverity;
    }

    public void setBlockageSeverity(BlockageSeverity blockageSeverity) {
        this.blockageSeverity = blockageSeverity;
    }

    public DamageSeverity getDamageSeverity() {
        return damageSeverity;
    }

    public void setDamageSeverity(DamageSeverity damageSeverity) {
        this.damageSeverity = damageSeverity;
    }

    public DrainCondition getOverallCondition() {
        return overallCondition;
    }

    public void setOverallCondition(DrainCondition overallCondition) {
        this.overallCondition = overallCondition;
    }

    public InspectionStatus getStatus() {
        return status;
    }

    public void setStatus(InspectionStatus status) {
        this.status = status;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }

    public DataSourceType getDataSource() {
        return dataSource;
    }

    public void setDataSource(DataSourceType dataSource) {
        this.dataSource = dataSource;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * Computes normalized physical condition severity [0..100] from blockage (60%) and structural damage (40%).
     */
    public double computeConditionScore() {
        double blockageScore = switch (blockageSeverity) {
            case NONE -> 0.0;
            case LOW -> 25.0;
            case MODERATE -> 55.0;
            case HIGH -> 80.0;
            case SEVERE -> 100.0;
        };
        double damageScore = switch (damageSeverity) {
            case NONE -> 0.0;
            case MINOR -> 20.0;
            case MODERATE -> 50.0;
            case MAJOR -> 80.0;
            case COLLAPSED -> 100.0;
        };
        return 0.60 * blockageScore + 0.40 * damageScore;
    }

    @Override
    public void validate() {
        ValidationUtils.requirePositive(drainId, "Drain ID");
        ValidationUtils.requireNonBlank(inspectorName, "Inspector name");
        if (inspectionDate == null) {
            throw new ValidationException("Inspection date must not be null.");
        }
        if (status == null) {
            throw new ValidationException("Inspection status must not be null.");
        }
        if (status == InspectionStatus.COMPLETED) {
            ValidationUtils.requireNotFutureDate(inspectionDate, "Completed inspection date");
        }
        if (blockageSeverity == null || damageSeverity == null || overallCondition == null) {
            throw new ValidationException("Blockage severity, damage severity, and overall condition are required.");
        }
        if (overallCondition == DrainCondition.UNINSPECTED) {
            throw new ValidationException("An inspection's overall condition cannot be UNINSPECTED.");
        }
    }
}
