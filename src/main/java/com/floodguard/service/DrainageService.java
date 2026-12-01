package com.floodguard.service;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.exception.BusinessRuleException;
import com.floodguard.exception.EntityNotFoundException;
import com.floodguard.model.DrainageRecord;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.DrainType;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Business service managing stormwater drainage registration, overloaded search,
 * polymorphic domain conversion, and collection-based inspection overdue analytics.
 */
public class DrainageService {

    private final DrainageDao drainageDao;

    public DrainageService(DatabaseConnection db) {
        this(new DrainageDao(db));
    }

    public DrainageService(DrainageDao drainageDao) {
        this.drainageDao = Objects.requireNonNull(drainageDao, "DrainageDao must not be null");
    }

    public long registerDrain(Drainage drain) {
        Objects.requireNonNull(drain, "Drainage domain object must not be null");
        drain.validate();
        if (drainageDao.findByCode(drain.getDrainCode()).isPresent()) {
            throw new BusinessRuleException("Drain code already exists: " + drain.getDrainCode());
        }
        DrainageRecord rec = drain.toRecord();
        long id = drainageDao.save(rec);
        drain.setId(id);
        return id;
    }

    public boolean updateDrain(Drainage drain) {
        Objects.requireNonNull(drain, "Drainage domain object must not be null");
        drain.validate();
        drainageDao.findById(drain.getId())
            .orElseThrow(() -> new EntityNotFoundException("Drain not found with ID: " + drain.getId()));
        drainageDao.findByCode(drain.getDrainCode())
            .filter(other -> other.getDrainId() != drain.getId())
            .ifPresent(other -> {
                throw new BusinessRuleException("Drain code already exists: " + drain.getDrainCode());
            });
        return drainageDao.update(drain.toRecord());
    }

    public boolean deleteDrain(long drainId, boolean forceCascade) {
        drainageDao.findById(drainId)
            .orElseThrow(() -> new EntityNotFoundException("Drain not found with ID: " + drainId));
        if (!forceCascade && drainageDao.hasDependentRecords(drainId)) {
            throw new BusinessRuleException(
                "Cannot delete drain " + drainId + " while inspections or maintenance records exist.");
        }
        return drainageDao.deleteById(drainId);
    }

    public Drainage getById(long drainId) {
        DrainageRecord rec = drainageDao.findById(drainId)
            .orElseThrow(() -> new EntityNotFoundException("Drain not found with ID: " + drainId));
        return Drainage.fromRecord(rec);
    }

    public List<Drainage> findAllAsDomain() {
        return drainageDao.findAll().stream()
            .map(Drainage::fromRecord)
            .toList();
    }

    /**
     * Overloaded keyword-only search across drain code, location name, and description.
     */
    public List<Drainage> search(String keyword) {
        return search(null, null, null, keyword);
    }

    /**
     * Overloaded multi-criteria search combining drain type, condition, provenance, and keyword.
     */
    public List<Drainage> search(DrainType type, DrainCondition condition,
                                 DataSourceType dataSource, String keyword) {
        return drainageDao.search(type, condition, dataSource, keyword).stream()
            .map(Drainage::fromRecord)
            .toList();
    }

    /**
     * Polymorphically identifies drains whose inspection is missing or past tier cadence.
     */
    public List<Drainage> findDrainsNeedingInspection(LocalDate asOf) {
        LocalDate referenceDate = asOf == null ? LocalDate.now() : asOf;
        return findAllAsDomain().stream()
            .filter(d -> d.isInspectionOverdue(referenceDate))
            .toList();
    }

    public Map<DrainType, Long> countByDrainType() {
        return findAllAsDomain().stream()
            .collect(Collectors.groupingBy(Drainage::getDrainType, Collectors.counting()));
    }

    public Map<DrainCondition, Long> countByCondition() {
        return findAllAsDomain().stream()
            .collect(Collectors.groupingBy(Drainage::getCurrentCondition, Collectors.counting()));
    }
}
