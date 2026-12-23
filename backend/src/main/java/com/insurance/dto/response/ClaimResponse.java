package com.insurance.dto.response;

import com.insurance.entity.ClaimStatus;
import com.insurance.entity.ClaimType;
import com.insurance.entity.PolicyCategory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ClaimResponse(
        Long id,
        String claimNumber,
        Long policyId,
        String policyNumber,
        String planName,
        PolicyCategory category,
        Long customerId,
        String customerName,
        ClaimType claimType,
        LocalDate incidentDate,
        String description,
        BigDecimal claimedAmount,
        BigDecimal approvedAmount,
        ClaimStatus status,
        Long reviewerId,
        String reviewerName,
        String reviewRemarks,
        LocalDateTime submittedAt,
        LocalDateTime reviewedAt,
        LocalDateTime settledAt
) {
}
