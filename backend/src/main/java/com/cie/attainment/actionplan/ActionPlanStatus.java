package com.cie.attainment.actionplan;

/** Lifecycle statuses matching {@code ck_action_plans_status} in {@code V8__action_plans_and_snapshots.sql}. */
public enum ActionPlanStatus {
    DRAFT,
    SUBMITTED,
    REVISION_REQUESTED,
    APPROVED,
    CLOSED;

    public boolean isEditable() {
        return this == DRAFT || this == REVISION_REQUESTED;
    }
}
