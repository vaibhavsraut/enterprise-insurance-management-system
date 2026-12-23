package com.insurance.dto.request;

import com.insurance.entity.PolicyCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PlanRequest(
        @NotBlank(message = "Plan code is required")
        @Size(max = 30, message = "Plan code must be at most 30 characters")
        @Pattern(regexp = "^[A-Z0-9-]+$", message = "Plan code must use uppercase letters, digits and hyphens only")
        String planCode,

        @NotBlank(message = "Plan name is required")
        @Size(max = 120, message = "Plan name must be at most 120 characters")
        String name,

        @NotNull(message = "Category is required")
        PolicyCategory category,

        @Size(max = 500, message = "Description must be at most 500 characters")
        String description,

        @NotNull(message = "Base premium is required")
        @DecimalMin(value = "1.00", message = "Base premium must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Base premium must have at most 2 decimals")
        BigDecimal basePremium,

        @NotNull(message = "Minimum coverage is required")
        @DecimalMin(value = "1.00", message = "Minimum coverage must be greater than zero")
        BigDecimal minCoverage,

        @NotNull(message = "Maximum coverage is required")
        @DecimalMin(value = "1.00", message = "Maximum coverage must be greater than zero")
        BigDecimal maxCoverage,

        @NotNull(message = "Minimum age is required")
        @Min(value = 18, message = "Minimum age must be at least 18")
        @Max(value = 100, message = "Minimum age must be at most 100")
        Integer minAge,

        @NotNull(message = "Maximum age is required")
        @Min(value = 18, message = "Maximum age must be at least 18")
        @Max(value = 100, message = "Maximum age must be at most 100")
        Integer maxAge,

        @NotNull(message = "Minimum term is required")
        @Min(value = 1, message = "Minimum term must be at least 1 year")
        @Max(value = 40, message = "Minimum term must be at most 40 years")
        Integer minTermYears,

        @NotNull(message = "Maximum term is required")
        @Min(value = 1, message = "Maximum term must be at least 1 year")
        @Max(value = 40, message = "Maximum term must be at most 40 years")
        Integer maxTermYears
) {
}
