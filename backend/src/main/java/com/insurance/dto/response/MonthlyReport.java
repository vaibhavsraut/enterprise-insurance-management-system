package com.insurance.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record MonthlyReport(
        int months,
        String fromMonth,
        String toMonth,
        List<MonthlyPremiumPoint> points,
        BigDecimal totalPremiumCollected,
        BigDecimal totalClaimsSettled
) {
}
