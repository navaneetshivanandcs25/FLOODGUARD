package com.floodguard.service;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.dao.InspectionDao;
import com.floodguard.exception.EntityNotFoundException;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.enums.InspectionStatus;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Business service managing field inspections and transactionally synchronizing
 * parent drainage condition and last inspection dates.
 */
public class InspectionService {

    private final DatabaseConnection db;
    private final InspectionDao inspectionDao;
    private final DrainageDao drainageDao;

    public InspectionService(DatabaseConnection db) {
        this(db, new InspectionDao(db), new DrainageDao(db));
    }

    public InspectionService(DatabaseConnection db, InspectionDao inspectionDao, DrainageDao drainageDao) {
        this.db = Objects.requireNonNull(db);
        this.inspectionDao = Objects.requireNonNull(inspectionDao);
        this.drainageDao = Objects.requireNonNull(drainageDao);
    }

    /**
     * Validates and persists an inspection. When {@code status == COMPLETED}, atomically updates
     * {@code drainage_locations.current_condition} and {@code last_inspection_date}.
     */
    public long recordInspection(InspectionRecord inspection) {
        Objects.requireNonNull(inspection, "InspectionRecord must not be null");
        inspection.validate();
        drainageDao.findById(inspection.getDrainId())
            .orElseThrow(() -> new EntityNotFoundException("Drain not found with ID: " + inspection.getDrainId()));

        return db.executeInTransaction(conn -> {
            long id = inspectionDao.save(conn, inspection);
            if (inspection.getStatus() == InspectionStatus.COMPLETED) {
                drainageDao.updateConditionAndInspectionDate(
                    conn, inspection.getDrainId(), inspection.getOverallCondition(), inspection.getInspectionDate());
            }
            return id;
        });
    }

    public List<InspectionRecord> getHistoryForDrain(long drainId) {
        return inspectionDao.findByDrainId(drainId);
    }

    public List<InspectionRecord> getRecentInspections(int limit) {
        return inspectionDao.findRecent(Math.max(1, limit));
    }

    public Optional<InspectionRecord> getLatestCompletedInspection(long drainId) {
        return inspectionDao.findLatestCompletedByDrainId(drainId);
    }
}
