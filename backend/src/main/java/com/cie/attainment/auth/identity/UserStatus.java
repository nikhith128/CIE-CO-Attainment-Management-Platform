package com.cie.attainment.auth.identity;

/** Account state; matches the {@code ck_users_status} constraint in {@code V2__core_identity.sql}. */
public enum UserStatus {
    ACTIVE,
    INACTIVE,
    LOCKED
}
