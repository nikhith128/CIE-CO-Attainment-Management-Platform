package com.cie.attainment.configuration;

/** Denominator handling for non-numeric mark states matching {@code ck_policy_mark_rules}. */
public enum MarkInclusionRule {
    EXCLUDE_FROM_DENOMINATOR,
    COUNT_AS_ZERO
}
