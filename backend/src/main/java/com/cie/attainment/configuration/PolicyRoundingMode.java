package com.cie.attainment.configuration;

/**
 * Rounding modes historically accepted by {@code ck_policy_rounding}.
 *
 * <p>Only {@link #ROUNDUP} may be used for new policies: it reproduces Excel {@code ROUNDUP}
 * (away from zero) exactly, as required by AGENTS.md section 7.1 and docs/11. The other constants
 * remain so existing rows written before migration V14 can still be read.</p>
 */
public enum PolicyRoundingMode {
    ROUNDUP,
    ROUND_HALF_UP,
    ROUND_HALF_EVEN,
    TRUNCATE
}
