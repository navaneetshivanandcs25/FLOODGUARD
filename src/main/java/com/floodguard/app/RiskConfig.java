package com.floodguard.app;

import com.floodguard.exception.RiskCalculationException;
import com.floodguard.model.enums.PriorityCategory;

/**
 * Validated configuration for Drainage Priority Score (DPS) weights, normalization caps,
 * spatial radius, and priority category thresholds.
 */
public final class RiskConfig {

    public static final String PRIORITY_DISCLAIMER =
        "Note: DPS is a relative maintenance prioritisation index for engineering decision support, "
            + "not a flood forecast or probability.";

    private final double weightFlood;
    private final double weightCondition;
    private final double weightImpact;
    private final double weightMaintenance;
    private final double weightPopulation;

    private final double floodSearchRadiusMeters;
    private final double floodExposureCap;
    private final int maintenanceCapDays;

    private final double criticalThreshold;
    private final double highThreshold;
    private final double moderateThreshold;

    private RiskConfig(double weightFlood, double weightCondition, double weightImpact,
                       double weightMaintenance, double weightPopulation,
                       double floodSearchRadiusMeters, double floodExposureCap, int maintenanceCapDays,
                       double criticalThreshold, double highThreshold, double moderateThreshold) {
        validateWeights(weightFlood, weightCondition, weightImpact, weightMaintenance, weightPopulation);
        validateParameters(floodSearchRadiusMeters, floodExposureCap, maintenanceCapDays,
            criticalThreshold, highThreshold, moderateThreshold);

        this.weightFlood = weightFlood;
        this.weightCondition = weightCondition;
        this.weightImpact = weightImpact;
        this.weightMaintenance = weightMaintenance;
        this.weightPopulation = weightPopulation;
        this.floodSearchRadiusMeters = floodSearchRadiusMeters;
        this.floodExposureCap = floodExposureCap;
        this.maintenanceCapDays = maintenanceCapDays;
        this.criticalThreshold = criticalThreshold;
        this.highThreshold = highThreshold;
        this.moderateThreshold = moderateThreshold;
    }

    public static RiskConfig defaults() {
        return new RiskConfig(0.30, 0.25, 0.20, 0.15, 0.10, 500.0, 3.0, 365, 75.0, 55.0, 35.0);
    }

    public static RiskConfig withWeights(double weightFlood, double weightCondition, double weightImpact,
                                       double weightMaintenance, double weightPopulation) {
        return new RiskConfig(weightFlood, weightCondition, weightImpact, weightMaintenance, weightPopulation,
            500.0, 3.0, 365, 75.0, 55.0, 35.0);
    }

    public static RiskConfig of(double weightFlood, double weightCondition, double weightImpact,
                                double weightMaintenance, double weightPopulation,
                                double floodSearchRadiusMeters, double floodExposureCap, int maintenanceCapDays,
                                double criticalThreshold, double highThreshold, double moderateThreshold) {
        return new RiskConfig(weightFlood, weightCondition, weightImpact, weightMaintenance, weightPopulation,
            floodSearchRadiusMeters, floodExposureCap, maintenanceCapDays,
            criticalThreshold, highThreshold, moderateThreshold);
    }

    public PriorityCategory classify(double totalDps) {
        if (totalDps >= criticalThreshold) {
            return PriorityCategory.CRITICAL;
        }
        if (totalDps >= highThreshold) {
            return PriorityCategory.HIGH;
        }
        if (totalDps >= moderateThreshold) {
            return PriorityCategory.MODERATE;
        }
        return PriorityCategory.LOW;
    }

    private static void validateWeights(double wF, double wC, double wI, double wM, double wP) {
        double[] all = { wF, wC, wI, wM, wP };
        double sum = 0.0;
        for (double w : all) {
            if (!Double.isFinite(w) || w < 0.0 || w > 1.0) {
                throw new RiskCalculationException("Each DPS weight must be finite and within [0, 1].");
            }
            sum += w;
        }
        if (Math.abs(sum - 1.0) > 1e-6) {
            throw new RiskCalculationException("DPS weights must sum to 1.0 (actual sum=" + sum + ").");
        }
    }

    private static void validateParameters(double radius, double capF, int capM,
                                           double critical, double high, double moderate) {
        if (!Double.isFinite(radius) || radius <= 0.0) {
            throw new RiskCalculationException("Flood search radius must be positive.");
        }
        if (!Double.isFinite(capF) || capF <= 0.0) {
            throw new RiskCalculationException("Flood exposure cap must be positive.");
        }
        if (capM <= 0) {
            throw new RiskCalculationException("Maintenance cap days must be positive.");
        }
        if (!(moderate > 0.0 && moderate < high && high < critical && critical <= 100.0)) {
            throw new RiskCalculationException("Priority thresholds must satisfy 0 < moderate < high < critical <= 100.");
        }
    }

    public double getWeightFlood() {
        return weightFlood;
    }

    public double getWeightCondition() {
        return weightCondition;
    }

    public double getWeightImpact() {
        return weightImpact;
    }

    public double getWeightMaintenance() {
        return weightMaintenance;
    }

    public double getWeightPopulation() {
        return weightPopulation;
    }

    public double getFloodSearchRadiusMeters() {
        return floodSearchRadiusMeters;
    }

    public double getFloodExposureCap() {
        return floodExposureCap;
    }

    public int getMaintenanceCapDays() {
        return maintenanceCapDays;
    }

    public double getCriticalThreshold() {
        return criticalThreshold;
    }

    public double getHighThreshold() {
        return highThreshold;
    }

    public double getModerateThreshold() {
        return moderateThreshold;
    }
}
