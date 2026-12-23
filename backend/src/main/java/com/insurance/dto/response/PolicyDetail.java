package com.insurance.dto.response;

import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.entity.RiskLevel;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record PolicyDetail(
        Long id,
        String policyNumber,
        Long customerId,
        String customerName,
        String customerEmail,
        Long planId,
        String planName,
        PolicyCategory category,
        PolicyStatus status,
        int ageAtIssue,
        BigDecimal coverageAmount,
        int termYears,
        RiskLevel riskLevel,
        BigDecimal annualPremium,
        LocalDate startDate,
        LocalDate endDate,
        LocalDate nextDueDate,
        LocalDateTime createdAt,
        PremiumBreakdown premiumBreakdown,
        List<NomineeResponse> nominees,
        BigDecimal nomineeTotalShare,
        boolean nomineesComplete
) {
}
