package com.insurance.dto.response;

import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record UpcomingRenewalResponse(
        Long policyId,
        String policyNumber,
        String customerName,
        String planName,
        PolicyCategory category,
        PolicyStatus status,
        LocalDate nextDueDate,
        BigDecimal annualPremium
) {
}
