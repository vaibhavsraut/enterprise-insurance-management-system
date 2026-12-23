package com.insurance.entity;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle of a policy.
 * ACTIVE  -> LAPSED, CANCELLED, EXPIRED
 * LAPSED  -> ACTIVE (after a premium payment), CANCELLED, EXPIRED
 * CANCELLED and EXPIRED are final states.
 */
public enum PolicyStatus {
    ACTIVE,
    LAPSED,
    CANCELLED,
    EXPIRED;

    public Set<PolicyStatus> allowedNextStatuses() {
        return switch (this) {
            case ACTIVE -> EnumSet.of(LAPSED, CANCELLED, EXPIRED);
            case LAPSED -> EnumSet.of(ACTIVE, CANCELLED, EXPIRED);
            case CANCELLED, EXPIRED -> EnumSet.noneOf(PolicyStatus.class);
        };
    }

    public boolean canTransitionTo(PolicyStatus target) {
        return allowedNextStatuses().contains(target);
    }
}
