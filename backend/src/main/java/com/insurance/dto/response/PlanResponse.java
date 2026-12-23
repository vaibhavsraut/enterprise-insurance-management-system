package com.insurance.dto.response;

import com.insurance.entity.PolicyCategory;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PlanResponse(
        Long id,
        String planCode,
        String name,
        PolicyCategory category,
        String description,
        BigDecimal basePremium,
        BigDecimal minCoverage,
        BigDecimal maxCoverage,
        int minAge,
        int maxAge,
        int minTermYears,
        int maxTermYears,
        boolean active,
        LocalDateTime createdAt
) {
}
