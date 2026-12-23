package com.insurance.entity;

/**
 * Claim workflow:
 * SUBMITTED -> UNDER_REVIEW -> APPROVED -> SETTLED
 *                          \-> REJECTED
 */
public enum ClaimStatus {
    SUBMITTED,
    UNDER_REVIEW,
    APPROVED,
    REJECTED,
    SETTLED
}
