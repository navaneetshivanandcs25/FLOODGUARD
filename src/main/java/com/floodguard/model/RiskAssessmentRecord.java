package com.floodguard.model;

import com.floodguard.model.enums.PriorityCategory;

import java.time.Instant;

/**
 * Persistence entity representing a calculated Drainage Priority Score in {@code risk_assessments}.
 */
public class RiskAssessmentRecord {

    private long assessmentId;
    private long drainId;
    private double floodScoreF;
    private double conditionScoreC;
    private double impactScoreI;
    private double maintenanceDelayM;
    private double populationScoreP;
    private double totalDps;
    private PriorityCategory priorityCategory;
    private boolean uninspected;
    private String explanationSummary;
    private Instant assessedAt;

    public long getAssessmentId() {
        return assessmentId;
    }

    public void setAssessmentId(long assessmentId) {
        this.assessmentId = assessmentId;
    }

    public long getDrainId() {
        return drainId;
    }

    public void setDrainId(long drainId) {
        this.drainId = drainId;
    }

    public double getFloodScoreF() {
        return floodScoreF;
    }

    public void setFloodScoreF(double floodScoreF) {
        this.floodScoreF = floodScoreF;
    }

    public double getConditionScoreC() {
        return conditionScoreC;
    }

    public void setConditionScoreC(double conditionScoreC) {
        this.conditionScoreC = conditionScoreC;
    }

    public double getImpactScoreI() {
        return impactScoreI;
    }

    public void setImpactScoreI(double impactScoreI) {
        this.impactScoreI = impactScoreI;
    }

    public double getMaintenanceDelayM() {
        return maintenanceDelayM;
    }

    public void setMaintenanceDelayM(double maintenanceDelayM) {
        this.maintenanceDelayM = maintenanceDelayM;
    }

    public double getPopulationScoreP() {
        return populationScoreP;
    }

    public void setPopulationScoreP(double populationScoreP) {
        this.populationScoreP = populationScoreP;
    }

    public double getTotalDps() {
        return totalDps;
    }

    public void setTotalDps(double totalDps) {
        this.totalDps = totalDps;
    }

    public PriorityCategory getPriorityCategory() {
        return priorityCategory;
    }

    public void setPriorityCategory(PriorityCategory priorityCategory) {
        this.priorityCategory = priorityCategory;
    }

    public boolean isUninspected() {
        return uninspected;
    }

    public void setUninspected(boolean uninspected) {
        this.uninspected = uninspected;
    }

    public String getExplanationSummary() {
        return explanationSummary;
    }

    public void setExplanationSummary(String explanationSummary) {
        this.explanationSummary = explanationSummary;
    }

    public Instant getAssessedAt() {
        return assessedAt;
    }

    public void setAssessedAt(Instant assessedAt) {
        this.assessedAt = assessedAt;
    }
}
