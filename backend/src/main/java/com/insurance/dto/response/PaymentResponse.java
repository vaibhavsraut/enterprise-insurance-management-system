package com.insurance.dto.response;

import com.insurance.entity.PaymentMethod;
import com.insurance.entity.PaymentStatus;
import com.insurance.entity.PaymentType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PaymentResponse(
        Long id,
        String receiptReference,
        PaymentType paymentType,
        Long policyId,
        String policyNumber,
        Long claimId,
        String claimNumber,
        BigDecimal amount,
        PaymentMethod method,
        PaymentStatus status,
        LocalDate paymentDate,
        String notes,
        Long recordedById,
        String recordedByName,
        LocalDateTime createdAt
) {
}
