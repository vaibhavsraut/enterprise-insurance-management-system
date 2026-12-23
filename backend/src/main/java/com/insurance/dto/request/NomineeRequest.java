package com.insurance.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NomineeRequest(
        @NotBlank(message = "Nominee name is required")
        @Size(max = 100, message = "Nominee name must be at most 100 characters")
        String name,

        @NotBlank(message = "Relationship is required")
        @Size(max = 50, message = "Relationship must be at most 50 characters")
        String relationship,

        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,

        @NotNull(message = "Share percent is required")
        @DecimalMin(value = "0.01", message = "Share percent must be greater than zero")
        @DecimalMax(value = "100.00", message = "Share percent cannot be more than 100")
        @Digits(integer = 3, fraction = 2, message = "Share percent can have at most 2 decimals")
        BigDecimal sharePercent
) {
}
