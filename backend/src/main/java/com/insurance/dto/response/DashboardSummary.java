package com.insurance.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Aggregated numbers for the staff dashboard. Every value comes from SQL
 * aggregation queries, except the date in the header.
 */
public record DashboardSummary(
        LocalDate asOfDate,
        int renewalWindowDays,
        long totalPolicies,
        long activePolicies,
        long lapsedPolicies,
        long cancelledPolicies,
        long expiredPolicies,
        long totalCustomers,
        BigDecimal premiumCollected,
        BigDecimal claimsSettled,
        long totalClaims,
        long pendingClaims,
        Map<String, Long> claimsByStatus,
        List<CategoryMix> policyMix,
        List<UpcomingRenewalResponse> upcomingRenewals
) {
}
