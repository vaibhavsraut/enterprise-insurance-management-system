package com.insurance.dto.request;

import com.insurance.entity.PolicyStatus;
import jakarta.validation.constraints.NotNull;

public record PolicyStatusUpdateRequest(
        @NotNull(message = "Target status is required")
        PolicyStatus status
) {
}
