package com.floodguard.service;

import com.floodguard.app.RiskConfig;
import com.floodguard.exception.RiskCalculationException;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.Ward;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.domain.FloodIncident;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RiskBreakdown;
import com.floodguard.model.risk.RiskContext;
import com.floodguard.util.GeoUtils;

import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Objects;

/**
 * Transparent, deterministic multi-criteria Risk Assessment Engine computing
 * normalized Drainage Priority Scores (DPS) on a [0, 100] scale with full component explainability.
 */
public class RiskAssessmentEngine {

    public static final double UNINSPECTED_CONDITION_BASELINE = 50.0;
    public static final double UNKNOWN_MAINTENANCE_BASELINE = 60.0;
    public static final double UNMAPPED_WARD_POPULATION_BASELINE = 50.0;
    public static final double BBMP_URBAN_DRAINAGE_DEFICIT_BASELINE = 19.1;
    private static final double MIN_WARD_POP = 20_000.0;
    private static final double MAX_WARD_POP = 100_000.0;
    private static final double DEGREE_BOUND_MARGIN = 0.006;

    private final RiskConfig config;

    public RiskAssessmentEngine() {
        this(RiskConfig.defaults());
    }

    public RiskAssessmentEngine(RiskConfig config) {
        this.config = Objects.requireNonNull(config, "RiskConfig must not be null");
    }

    public RiskConfig getConfig() {
        return config;
    }

    /**
     * Evaluates a single drainage asset against its {@link RiskContext} and returns a full {@link RiskBreakdown}.
     */
    public RiskBreakdown evaluate(Drainage drain, RiskContext context) {
        if (drain == null || context == null) {
            throw new RiskCalculationException("Drainage and RiskContext must not be null.");
        }

        // 1. Historical Flood Vulnerability (F)
        double radius = config.getFloodSearchRadiusMeters();
        double rawExposure = 0.0;
        int nearbyCount = 0;
        for (FloodIncident incident : context.floodIncidents()) {
            if (Math.abs(drain.getLatitude() - incident.getLatitude()) > DEGREE_BOUND_MARGIN
                || Math.abs(drain.getLongitude() - incident.getLongitude()) > DEGREE_BOUND_MARGIN) {
                continue;
            }
            double dist = GeoUtils.haversineMeters(
                drain.getLatitude(), drain.getLongitude(),
                incident.getLatitude(), incident.getLongitude());
            if (dist <= radius) {
                nearbyCount++;
                double proximityWeight = 1.0 - (dist / radius);
                rawExposure += proximityWeight * incident.getSeverityMultiplier();
            }
        }
        double scoreF = clamp100(100.0 * (rawExposure / config.getFloodExposureCap()));

        // 2. Physical Drain Condition (C)
        InspectionRecord insp = context.latestCompletedInspection();
        boolean uninspected = false;
        double scoreC;
        String conditionDetail;
        if (insp != null) {
            scoreC = clamp100(insp.computeConditionScore());
            conditionDetail = String.format(Locale.ROOT,
                "Inspected (%s blockage, %s damage -> %.1f)",
                insp.getBlockageSeverity(), insp.getDamageSeverity(), scoreC);
        } else if (drain.getCurrentCondition() != DrainCondition.UNINSPECTED) {
            scoreC = conditionBaselineFromDrainState(drain.getCurrentCondition());
            conditionDetail = String.format(Locale.ROOT,
                "Condition=%s (no formal inspection record, inferred %.1f)",
                drain.getCurrentCondition(), scoreC);
        } else {
            uninspected = true;
            scoreC = UNINSPECTED_CONDITION_BASELINE;
            conditionDetail = "UNINSPECTED baseline (C=50.0)";
        }

        // 3. Infrastructure Impact (I)
        double tierScore = drain.getHierarchyCriticalityScore();
        double lengthScore = clamp100(100.0 * (drain.getComputedLengthMeters() / Drainage.LENGTH_SATURATION_METERS));
        Ward ward = context.ward();
        boolean wardUnmapped = (ward == null);
        double wardDeficit = BBMP_URBAN_DRAINAGE_DEFICIT_BASELINE;
        if (ward != null && ward.getOpenDrainPct() != null && ward.getNoDrainPct() != null) {
            wardDeficit = clamp100(ward.getOpenDrainPct().doubleValue() + 2.0 * ward.getNoDrainPct().doubleValue());
        }
        double scoreI = clamp100(0.55 * tierScore + 0.25 * lengthScore + 0.20 * wardDeficit);

        // 4. Maintenance Delay (M)
        boolean missingMaintHistory = (drain.getLastMaintenanceDate() == null);
        double scoreM;
        String maintDetail;
        if (!missingMaintHistory) {
            long days = Math.max(0L, ChronoUnit.DAYS.between(drain.getLastMaintenanceDate(), context.asOfDate()));
            scoreM = clamp100(100.0 * ((double) days / config.getMaintenanceCapDays()));
            maintDetail = days + " days since maintenance";
        } else {
            scoreM = UNKNOWN_MAINTENANCE_BASELINE;
            maintDetail = "No maintenance history (baseline 60.0)";
        }
        if (context.hasOverduePendingMaintenance()) {
            scoreM = clamp100(scoreM + 20.0);
            maintDetail += " +20 overdue work order";
        }

        // 5. Population Exposure (P)
        double scoreP;
        String popDetail;
        if (ward != null) {
            scoreP = clamp100(100.0 * ((ward.getPopulation() - MIN_WARD_POP) / (MAX_WARD_POP - MIN_WARD_POP)));
            popDetail = String.format(Locale.ROOT, "Ward %d (%s, pop %,d)",
                ward.getWardNum(), ward.getWardName(), ward.getPopulation());
        } else {
            scoreP = UNMAPPED_WARD_POPULATION_BASELINE;
            popDetail = "Ward unmapped (city baseline 50.0)";
        }

        double wF = round2(config.getWeightFlood() * scoreF);
        double wC = round2(config.getWeightCondition() * scoreC);
        double wI = round2(config.getWeightImpact() * scoreI);
        double wM = round2(config.getWeightMaintenance() * scoreM);
        double wP = round2(config.getWeightPopulation() * scoreP);

        double rawTotal = config.getWeightFlood() * scoreF
            + config.getWeightCondition() * scoreC
            + config.getWeightImpact() * scoreI
            + config.getWeightMaintenance() * scoreM
            + config.getWeightPopulation() * scoreP;
        double totalDps = round2(clamp100(rawTotal));
        PriorityCategory category = config.classify(totalDps);

        String explanation = String.format(Locale.ROOT,
            "DPS=%.2f [%s] | F=%.2f (%d flood pts <=%.0fm) | C=%.2f (%s) | I=%.2f (%s, %.0fm) | "
                + "M=%.2f (%s) | P=%.2f (%s). %s",
            totalDps, category,
            round2(scoreF), nearbyCount, radius,
            round2(scoreC), conditionDetail,
            round2(scoreI), drain.getDrainType(), drain.getComputedLengthMeters(),
            round2(scoreM), maintDetail,
            round2(scoreP), popDetail,
            RiskConfig.PRIORITY_DISCLAIMER);

        return new RiskBreakdown(
            drain.getId(),
            drain.getDrainCode(),
            round2(scoreF),
            round2(scoreC),
            round2(scoreI),
            round2(scoreM),
            round2(scoreP),
            wF, wC, wI, wM, wP,
            totalDps,
            category,
            uninspected,
            wardUnmapped,
            missingMaintHistory,
            nearbyCount,
            explanation
        );
    }

    private static double conditionBaselineFromDrainState(DrainCondition condition) {
        return switch (condition) {
            case GOOD -> 15.0;
            case FAIR -> 40.0;
            case POOR -> 70.0;
            case CRITICAL -> 95.0;
            case UNINSPECTED -> UNINSPECTED_CONDITION_BASELINE;
        };
    }

    private static double clamp100(double value) {
        if (Double.isNaN(value) || value < 0.0) {
            return 0.0;
        }
        return Math.min(100.0, value);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
