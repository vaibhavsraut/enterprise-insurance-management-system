package com.insurance.dto.request;

import com.insurance.entity.ClaimType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ClaimCreateRequest(
        @NotNull(message = "Policy is required")
        Long policyId,

        @NotNull(message = "Claim type is required")
        ClaimType claimType,

        @NotNull(message = "Incident date is required")
        @PastOrPresent(message = "Incident date cannot be in the future")
        LocalDate incidentDate,

        @NotBlank(message = "Description is required")
        @Size(max = 1000, message = "Description must be at most 1000 characters")
        String description,

        @NotNull(message = "Claimed amount is required")
        @DecimalMin(value = "1.00", message = "Claimed amount must be greater than zero")
        @Digits(integer = 12, fraction = 2, message = "Claimed amount must have at most 2 decimals")
        BigDecimal claimedAmount
) {
}
