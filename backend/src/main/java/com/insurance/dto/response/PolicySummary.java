package com.insurance.dto.response;

import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.entity.RiskLevel;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PolicySummary(
        Long id,
        String policyNumber,
        Long customerId,
        String customerName,
        Long planId,
        String planName,
        PolicyCategory category,
        PolicyStatus status,
        BigDecimal coverageAmount,
        int termYears,
        RiskLevel riskLevel,
        BigDecimal annualPremium,
        LocalDate startDate,
        LocalDate endDate,
        LocalDate nextDueDate,
        LocalDateTime createdAt
) {
}
