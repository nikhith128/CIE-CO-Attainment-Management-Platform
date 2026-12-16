package com.cie.attainment.actionplan;

/** Action item statuses matching {@code ck_apa_status} in {@code V8__action_plans_and_snapshots.sql}. */
public enum ActionItemStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED
}
