package com.insurance.dto.request;

import com.insurance.entity.RiskLevel;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record PremiumQuoteRequest(
        @NotNull(message = "Plan is required")
        Long planId,

        @NotNull(message = "Age is required")
        @Min(value = 18, message = "Age must be at least 18")
        @Max(value = 100, message = "Age must be at most 100")
        Integer age,

        @NotNull(message = "Coverage amount is required")
        @DecimalMin(value = "1000.00", message = "Coverage amount must be at least 1000")
        BigDecimal coverageAmount,

        @NotNull(message = "Term is required")
        @Min(value = 1, message = "Term must be at least 1 year")
        @Max(value = 40, message = "Term must be at most 40 years")
        Integer termYears,

        @NotNull(message = "Risk level is required")
        RiskLevel riskLevel
) {
}
