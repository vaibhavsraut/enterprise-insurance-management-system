package com.insurance.dto.response;

import com.insurance.entity.PolicyCategory;
import com.insurance.entity.RiskLevel;

import java.math.BigDecimal;

/**
 * Full premium calculation result.
 *
 * grossPremium = basePremium x ageFactor x coverageFactor x termFactor x riskFactor
 * totalPremium = grossPremium + taxAmount
 */
public record PremiumBreakdown(
        Long planId,
        String planCode,
        String planName,
        PolicyCategory category,
        Integer age,
        String ageBand,
        BigDecimal coverageAmount,
        Integer termYears,
        RiskLevel riskLevel,
        BigDecimal basePremium,
        BigDecimal ageFactor,
        BigDecimal coverageFactor,
        BigDecimal termFactor,
        BigDecimal riskFactor,
        BigDecimal grossPremium,
        BigDecimal taxPercent,
        BigDecimal taxAmount,
        BigDecimal totalPremium,
        String currency
) {
}
