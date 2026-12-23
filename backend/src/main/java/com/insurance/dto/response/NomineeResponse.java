package com.insurance.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NomineeResponse(
        Long id,
        Long policyId,
        String name,
        String relationship,
        LocalDate dateOfBirth,
        BigDecimal sharePercent
) {
}
