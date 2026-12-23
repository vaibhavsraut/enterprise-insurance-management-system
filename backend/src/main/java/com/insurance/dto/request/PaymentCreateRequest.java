package com.insurance.dto.request;

import com.insurance.entity.PaymentMethod;
import com.insurance.entity.PaymentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PaymentCreateRequest(
        @NotNull(message = "Payment type is required")
        PaymentType paymentType,

        @NotNull(message = "Policy is required")
        Long policyId,

        /** Required for CLAIM_SETTLEMENT payments. */
        Long claimId,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "1.00", message = "Amount must be greater than zero")
        @Digits(integer = 12, fraction = 2, message = "Amount must have at most 2 decimals")
        BigDecimal amount,

        @NotNull(message = "Payment method is required")
        PaymentMethod method,

        @Size(max = 255, message = "Notes must be at most 255 characters")
        String notes,

        /** Optional payment date. Defaults to today. Future dates are not allowed. */
        LocalDate paymentDate
) {
}
