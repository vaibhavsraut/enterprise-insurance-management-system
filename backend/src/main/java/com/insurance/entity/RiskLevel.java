package com.insurance.entity;

import java.math.BigDecimal;

/** Risk profile of the insured person or asset. Each level maps to a premium factor. */
public enum RiskLevel {
    LOW(new BigDecimal("1.00")),
    MEDIUM(new BigDecimal("1.15")),
    HIGH(new BigDecimal("1.35"));

    private final BigDecimal factor;

    RiskLevel(BigDecimal factor) {
        this.factor = factor;
    }

    public BigDecimal factor() {
        return factor;
    }
}
