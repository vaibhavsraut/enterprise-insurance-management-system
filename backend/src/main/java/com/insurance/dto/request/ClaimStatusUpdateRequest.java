package com.insurance.dto.request;

import com.insurance.entity.ClaimStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ClaimStatusUpdateRequest(
        @NotNull(message = "Target status is required")
        ClaimStatus status,

        /** Required when the target status is APPROVED. Must not exceed the claimed amount. */
        @DecimalMin(value = "1.00", message = "Approved amount must be greater than zero")
        @Digits(integer = 12, fraction = 2, message = "Approved amount must have at most 2 decimals")
        BigDecimal approvedAmount,

        /** Required when the target status is REJECTED. */
        @Size(max = 500, message = "Remarks must be at most 500 characters")
        String remarks
) {
}
