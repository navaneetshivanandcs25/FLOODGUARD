package com.floodguard.model;

import com.floodguard.exception.ValidationException;
import com.floodguard.model.contracts.Validatable;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.MaintenanceStatus;
import com.floodguard.model.enums.MaintenanceWorkType;
import com.floodguard.util.ValidationUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence and domain entity representing a maintenance work order in {@code maintenance_records}.
 */
public class MaintenanceRecordEntity implements Validatable {

    private long maintenanceId;
    private long drainId;
    private MaintenanceWorkType workType;
    private MaintenanceStatus status = MaintenanceStatus.PENDING;
    private LocalDate scheduledDate;
    private LocalDate completedDate;
    private DrainCondition preCondition;
    private DrainCondition postCondition;
    private BigDecimal costEstimate;
    private String assignedTeam;
    private String remarks;
    private DataSourceType dataSource = DataSourceType.MANUAL_ENTRY;
    private Instant createdAt;

    public long getMaintenanceId() {
        return maintenanceId;
    }

    public void setMaintenanceId(long maintenanceId) {
        this.maintenanceId = maintenanceId;
    }

    public long getDrainId() {
        return drainId;
    }

    public void setDrainId(long drainId) {
        this.drainId = drainId;
    }

    public MaintenanceWorkType getWorkType() {
        return workType;
    }

    public void setWorkType(MaintenanceWorkType workType) {
        this.workType = workType;
    }

    public MaintenanceStatus getStatus() {
        return status;
    }

    public void setStatus(MaintenanceStatus status) {
        this.status = status;
    }

    public LocalDate getScheduledDate() {
        return scheduledDate;
    }

    public void setScheduledDate(LocalDate scheduledDate) {
        this.scheduledDate = scheduledDate;
    }

    public LocalDate getCompletedDate() {
        return completedDate;
    }

    public void setCompletedDate(LocalDate completedDate) {
        this.completedDate = completedDate;
    }

    public DrainCondition getPreCondition() {
        return preCondition;
    }

    public void setPreCondition(DrainCondition preCondition) {
        this.preCondition = preCondition;
    }

    public DrainCondition getPostCondition() {
        return postCondition;
    }

    public void setPostCondition(DrainCondition postCondition) {
        this.postCondition = postCondition;
    }

    public BigDecimal getCostEstimate() {
        return costEstimate;
    }

    public void setCostEstimate(BigDecimal costEstimate) {
        this.costEstimate = costEstimate;
    }

    public String getAssignedTeam() {
        return assignedTeam;
    }

    public void setAssignedTeam(String assignedTeam) {
        this.assignedTeam = assignedTeam;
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

    @Override
    public void validate() {
        ValidationUtils.requirePositive(drainId, "Drain ID");
        if (workType == null || status == null || preCondition == null) {
            throw new ValidationException("Work type, status, and pre-condition are required.");
        }
        if (scheduledDate == null) {
            throw new ValidationException("Scheduled date must not be null.");
        }
        ValidationUtils.requireNonNegative(costEstimate, "Cost estimate");
        if (status == MaintenanceStatus.COMPLETED) {
            if (completedDate == null) {
                throw new ValidationException("Completed date is required when maintenance status is COMPLETED.");
            }
            ValidationUtils.requireNotFutureDate(completedDate, "Completed date");
            if (completedDate.isBefore(scheduledDate)) {
                throw new ValidationException("Completed date cannot precede scheduled date.");
            }
        }
    }
}
