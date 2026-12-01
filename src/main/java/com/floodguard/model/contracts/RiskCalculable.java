package com.floodguard.model.contracts;

/**
 * Contract for infrastructure assets that contribute a normalized base impact score to risk assessment.
 */
public interface RiskCalculable {

    /**
     * Computes the asset's intrinsic structural/hierarchy impact base score normalized to [0, 100].
     */
    double calculateImpactBaseScore();

    /**
     * Returns a concise engineering label describing the asset's risk profile.
     */
    String getRiskLabel();
}
