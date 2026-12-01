package com.floodguard.model.risk;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.DrainType;
import com.floodguard.model.enums.PriorityCategory;

import java.time.Instant;

/**
 * Joined projection combining a drainage location's metadata with its latest DPS risk assessment.
 */
public record RankedDrainSummary(
    long drainId,
    String drainCode,
    DrainType drainType,
    Integer wardNum,
    String locationName,
    DrainCondition currentCondition,
    DataSourceType dataSource,
    double floodScoreF,
    double conditionScoreC,
    double impactScoreI,
    double maintenanceDelayM,
    double populationScoreP,
    double totalDps,
    PriorityCategory priorityCategory,
    boolean uninspected,
    String explanationSummary,
    Instant assessedAt
) {
}
