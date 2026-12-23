package com.insurance.dto.response;

import com.insurance.entity.PolicyCategory;

import java.math.BigDecimal;

/** One slice of the policy mix: how many policies exist in a category and their annualised premium. */
public record CategoryMix(
        PolicyCategory category,
        long policyCount,
        BigDecimal annualisedPremium
) {
}
