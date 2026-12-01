package com.floodguard.service;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.dao.InspectionDao;
import com.floodguard.dao.MaintenanceDao;
import com.floodguard.exception.BusinessRuleException;
import com.floodguard.exception.EntityNotFoundException;
import com.floodguard.exception.ValidationException;
import com.floodguard.model.DrainageRecord;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.MaintenanceRecordEntity;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.MaintenanceStatus;
import com.floodguard.util.ValidationUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Business service managing maintenance work orders, state-transition enforcement,
 * transactional completion updates, and pre/post-maintenance condition comparison.
 */
public class MaintenanceService {

    private final DatabaseConnection db;
    private final MaintenanceDao maintenanceDao;
    private final DrainageDao drainageDao;
    private final InspectionDao inspectionDao;

    public record PrePostComparison(
        long maintenanceId,
        long drainId,
        DrainCondition preCondition,
        DrainCondition postCondition,
        DrainCondition latestPostInspectionCondition,
        boolean improved
    ) {
    }

    public MaintenanceService(DatabaseConnection db) {
        this(db, new MaintenanceDao(db), new DrainageDao(db), new InspectionDao(db));
    }

    public MaintenanceService(DatabaseConnection db, MaintenanceDao maintenanceDao,
                              DrainageDao drainageDao, InspectionDao inspectionDao) {
        this.db = Objects.requireNonNull(db);
        this.maintenanceDao = Objects.requireNonNull(maintenanceDao);
        this.drainageDao = Objects.requireNonNull(drainageDao);
        this.inspectionDao = Objects.requireNonNull(inspectionDao);
    }

    public long createWorkOrder(MaintenanceRecordEntity record) {
        Objects.requireNonNull(record, "MaintenanceRecordEntity must not be null");
        DrainageRecord drain = drainageDao.findById(record.getDrainId())
            .orElseThrow(() -> new EntityNotFoundException("Drain not found with ID: " + record.getDrainId()));

        if (record.getPreCondition() == null) {
            record.setPreCondition(drain.getCurrentCondition());
        }
        record.validate();
        return maintenanceDao.save(record);
    }

    /**
     * Marks a work order {@code COMPLETED} inside a transaction and updates parent drain maintenance date & condition.
     */
    public void completeWorkOrder(long maintenanceId, LocalDate completedDate, DrainCondition postCondition, String remarks) {
        MaintenanceRecordEntity existing = maintenanceDao.findById(maintenanceId)
            .orElseThrow(() -> new EntityNotFoundException("Maintenance record not found: " + maintenanceId));

        if (existing.getStatus() == MaintenanceStatus.CANCELLED) {
            throw new BusinessRuleException("Cannot complete a cancelled maintenance work order (" + maintenanceId + ").");
        }
        if (existing.getStatus() == MaintenanceStatus.COMPLETED) {
            throw new BusinessRuleException("Maintenance work order " + maintenanceId + " is already COMPLETED.");
        }
        if (completedDate == null) {
            throw new ValidationException("Completed date is required.");
        }
        ValidationUtils.requireNotFutureDate(completedDate, "Completed date");
        if (completedDate.isBefore(existing.getScheduledDate())) {
            throw new ValidationException("Completed date cannot be earlier than scheduled date.");
        }
        if (postCondition == DrainCondition.UNINSPECTED) {
            throw new ValidationException("Post-maintenance condition cannot be UNINSPECTED.");
        }

        existing.setStatus(MaintenanceStatus.COMPLETED);
        existing.setCompletedDate(completedDate);
        existing.setPostCondition(postCondition);
        if (remarks != null && !remarks.isBlank()) {
            existing.setRemarks(remarks.trim());
        }
        existing.validate();

        db.executeInTransaction(conn -> {
            maintenanceDao.update(conn, existing);
            drainageDao.updateMaintenanceOutcome(conn, existing.getDrainId(), completedDate, postCondition);
            return null;
        });
    }

    public void updateStatus(long maintenanceId, MaintenanceStatus newStatus) {
        MaintenanceRecordEntity existing = maintenanceDao.findById(maintenanceId)
            .orElseThrow(() -> new EntityNotFoundException("Maintenance record not found: " + maintenanceId));
        if (existing.getStatus() == MaintenanceStatus.COMPLETED && newStatus != MaintenanceStatus.COMPLETED) {
            throw new BusinessRuleException("Cannot revert a COMPLETED maintenance work order.");
        }
        if (newStatus == MaintenanceStatus.COMPLETED) {
            throw new BusinessRuleException("Use completeWorkOrder(...) to mark maintenance COMPLETED with post-condition.");
        }
        existing.setStatus(newStatus);
        maintenanceDao.update(existing);
    }

    public List<MaintenanceRecordEntity> getHistoryForDrain(long drainId) {
        return maintenanceDao.findByDrainId(drainId);
    }

    public List<MaintenanceRecordEntity> getPendingWorkOrders() {
        return maintenanceDao.findByStatus(MaintenanceStatus.PENDING);
    }

    public List<MaintenanceRecordEntity> getAllWorkOrders() {
        return maintenanceDao.findAll();
    }

    /**
     * Compares pre-maintenance condition against post-maintenance condition and any subsequent completed inspection.
     */
    public Optional<PrePostComparison> comparePrePostCondition(long maintenanceId) {
        Optional<MaintenanceRecordEntity> opt = maintenanceDao.findById(maintenanceId);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        MaintenanceRecordEntity m = opt.get();
        DrainCondition postInspectionCond = null;
        if (m.getCompletedDate() != null) {
            postInspectionCond = inspectionDao.findByDrainId(m.getDrainId()).stream()
                .filter(i -> i.getInspectionDate() != null && !i.getInspectionDate().isBefore(m.getCompletedDate()))
                .map(InspectionRecord::getOverallCondition)
                .findFirst()
                .orElse(null);
        }

        DrainCondition effectiveAfter = postInspectionCond != null ? postInspectionCond : m.getPostCondition();
        boolean improved = effectiveAfter != null && conditionSeverityRank(effectiveAfter) < conditionSeverityRank(m.getPreCondition());

        return Optional.of(new PrePostComparison(
            m.getMaintenanceId(),
            m.getDrainId(),
            m.getPreCondition(),
            m.getPostCondition(),
            postInspectionCond,
            improved
        ));
    }

    private static int conditionSeverityRank(DrainCondition cond) {
        return switch (cond) {
            case GOOD -> 1;
            case FAIR -> 2;
            case UNINSPECTED -> 3;
            case POOR -> 4;
            case CRITICAL -> 5;
        };
    }
}
