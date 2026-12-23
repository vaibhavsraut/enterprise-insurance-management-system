package com.insurance.dto.request;

import com.insurance.entity.RiskLevel;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PolicyCreateRequest(
        @NotNull(message = "Plan is required")
        Long planId,

        @NotNull(message = "Coverage amount is required")
        @DecimalMin(value = "1000.00", message = "Coverage amount must be at least 1000")
        BigDecimal coverageAmount,

        @NotNull(message = "Term is required")
        @Min(value = 1, message = "Term must be at least 1 year")
        @Max(value = 40, message = "Term must be at most 40 years")
        Integer termYears,

        @NotNull(message = "Risk level is required")
        RiskLevel riskLevel,

        /** Optional cover start date. Defaults to today. Past dates are not allowed. */
        LocalDate startDate,

        /** Optional customer id. Only staff can issue a policy for another customer. */
        Long customerId
) {
}
