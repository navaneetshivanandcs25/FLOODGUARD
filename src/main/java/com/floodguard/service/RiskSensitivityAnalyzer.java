package com.floodguard.service;

import com.floodguard.app.RiskConfig;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.risk.RiskBreakdown;
import com.floodguard.model.risk.RiskContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Performs one-at-a-time weight perturbation sensitivity analysis (+/-0.10 with proportional renormalization)
 * to quantify ranking stability across the multi-criteria DPS weights.
 */
public final class RiskSensitivityAnalyzer {

    public record DrainScenario(Drainage drain, RiskContext context) {
    }

    public record SensitivityResult(
        String scenarioLabel,
        double topNOverlapPct,
        double meanAbsoluteRankShift,
        double spearmanCorrelation
    ) {
    }

    private RiskSensitivityAnalyzer() {
    }

    /**
     * Evaluates baseline ranking stability under +/- {@code delta} weight shifts for each of the 5 criteria.
     */
    public static List<SensitivityResult> analyze(List<DrainScenario> scenarios,
                                                  RiskConfig baseConfig,
                                                  double delta,
                                                  int topN) {
        if (scenarios == null || scenarios.size() < 2) {
            return List.of();
        }
        List<Long> baselineOrder = rankIds(scenarios, baseConfig);
        Map<Long, Integer> baseRank = toRankMap(baselineOrder);
        int effectiveTopN = Math.min(topN, baselineOrder.size());
        Set<Long> baseTopSet = new HashSet<>(baselineOrder.subList(0, effectiveTopN));

        double[] baseWeights = {
            baseConfig.getWeightFlood(),
            baseConfig.getWeightCondition(),
            baseConfig.getWeightImpact(),
            baseConfig.getWeightMaintenance(),
            baseConfig.getWeightPopulation()
        };
        String[] names = { "Flood (F)", "Condition (C)", "Impact (I)", "Maintenance (M)", "Population (P)" };

        List<SensitivityResult> results = new ArrayList<>();
        for (int idx = 0; idx < 5; idx++) {
            for (double sign : new double[] { +delta, -delta }) {
                RiskConfig perturbed = buildPerturbedConfig(baseWeights, idx, sign);
                List<Long> perturbedOrder = rankIds(scenarios, perturbed);
                Map<Long, Integer> pertRank = toRankMap(perturbedOrder);

                Set<Long> pertTopSet = new HashSet<>(perturbedOrder.subList(0, effectiveTopN));
                pertTopSet.retainAll(baseTopSet);
                double overlapPct = 100.0 * pertTopSet.size() / effectiveTopN;

                double sumAbsShift = 0.0;
                double sumSqDiff = 0.0;
                int n = baselineOrder.size();
                for (Long id : baselineOrder) {
                    int diff = baseRank.get(id) - pertRank.get(id);
                    sumAbsShift += Math.abs(diff);
                    sumSqDiff += (double) diff * diff;
                }
                double meanShift = sumAbsShift / n;
                double spearman = 1.0 - (6.0 * sumSqDiff) / ((double) n * ((double) n * n - 1.0));

                String label = String.format("%s %+.2f", names[idx], sign);
                results.add(new SensitivityResult(
                    label,
                    round2(overlapPct),
                    round2(meanShift),
                    Math.round(spearman * 10000.0) / 10000.0
                ));
            }
        }
        return results;
    }

    private static RiskConfig buildPerturbedConfig(double[] base, int targetIdx, double delta) {
        double newTarget = Math.max(0.0, Math.min(1.0, base[targetIdx] + delta));
        double remainingNew = 1.0 - newTarget;
        double remainingOld = 1.0 - base[targetIdx];

        double[] w = new double[5];
        for (int i = 0; i < 5; i++) {
            if (i == targetIdx) {
                w[i] = newTarget;
            } else {
                w[i] = remainingOld > 0.0 ? base[i] * (remainingNew / remainingOld) : remainingNew / 4.0;
            }
        }
        return RiskConfig.withWeights(w[0], w[1], w[2], w[3], w[4]);
    }

    private static List<Long> rankIds(List<DrainScenario> scenarios, RiskConfig cfg) {
        RiskAssessmentEngine engine = new RiskAssessmentEngine(cfg);
        return scenarios.stream()
            .map(s -> engine.evaluate(s.drain(), s.context()))
            .sorted(Comparator.comparingDouble(RiskBreakdown::totalDps).reversed()
                .thenComparingLong(RiskBreakdown::drainId))
            .map(RiskBreakdown::drainId)
            .toList();
    }

    private static Map<Long, Integer> toRankMap(List<Long> orderedIds) {
        Map<Long, Integer> map = new HashMap<>(orderedIds.size());
        for (int i = 0; i < orderedIds.size(); i++) {
            map.put(orderedIds.get(i), i + 1);
        }
        return map;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
