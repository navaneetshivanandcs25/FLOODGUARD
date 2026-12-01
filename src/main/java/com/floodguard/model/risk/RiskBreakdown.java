package com.floodguard.model.risk;

import com.floodguard.model.RiskAssessmentRecord;
import com.floodguard.model.enums.PriorityCategory;

/**
 * Explainable Drainage Priority Score breakdown exposing raw components, normalized sub-scores,
 * weighted contributions, data-completeness flags, and human-readable rationale.
 */
public record RiskBreakdown(
    long drainId,
    String drainCode,
    double floodScoreF,
    double conditionScoreC,
    double impactScoreI,
    double maintenanceDelayM,
    double populationScoreP,
    double weightedF,
    double weightedC,
    double weightedI,
    double weightedM,
    double weightedP,
    double totalDps,
    PriorityCategory priorityCategory,
    boolean uninspected,
    boolean wardUnmapped,
    boolean missingMaintenanceHistory,
    int nearbyFloodCount,
    String explanationSummary
) {

    public RiskAssessmentRecord toRecord() {
        RiskAssessmentRecord rec = new RiskAssessmentRecord();
        rec.setDrainId(drainId);
        rec.setFloodScoreF(floodScoreF);
        rec.setConditionScoreC(conditionScoreC);
        rec.setImpactScoreI(impactScoreI);
        rec.setMaintenanceDelayM(maintenanceDelayM);
        rec.setPopulationScoreP(populationScoreP);
        rec.setTotalDps(totalDps);
        rec.setPriorityCategory(priorityCategory);
        rec.setUninspected(uninspected);
        rec.setExplanationSummary(explanationSummary);
        return rec;
    }
}
