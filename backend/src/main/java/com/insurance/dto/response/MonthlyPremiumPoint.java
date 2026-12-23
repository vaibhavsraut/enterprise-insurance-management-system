package com.insurance.dto.response;

import java.math.BigDecimal;

/** One month of the collection chart. Month format: yyyy-MM. */
public record MonthlyPremiumPoint(
        String month,
        BigDecimal premiumCollected,
        BigDecimal claimsSettled
) {
}
