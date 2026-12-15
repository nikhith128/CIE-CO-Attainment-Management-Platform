package com.cie.attainment.calculation.engine;

/**
 * Pure, stateless, deterministic CIE &amp; CO attainment calculation engine.
 *
 * <p>Implementations must have zero dependencies on Spring, web, database, or Apache POI.</p>
 */
public interface CalculationEngine {

    CalculationResult calculate(CalculationInput input, CalculationPolicy policy);
}
