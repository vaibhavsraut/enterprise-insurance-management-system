package com.insurance.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record PolicyMixReport(
        long totalPolicies,
        BigDecimal annualisedPremium,
        List<CategoryMix> mix
) {
}
