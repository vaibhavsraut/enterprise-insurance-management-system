package com.insurance.dto.response;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Claims ratio report.
 * claimsRatioPercent = total settled amount / total claimed amount x 100.
 * approvalRatePercent = (approved + settled claims) / decided claims x 100.
 * A decided claim is one in APPROVED, REJECTED or SETTLED state.
 */
public record ClaimsReport(
        long totalClaims,
        Map<String, Long> claimsByStatus,
        BigDecimal totalClaimedAmount,
        BigDecimal totalApprovedAmount,
        BigDecimal totalSettledAmount,
        BigDecimal claimsRatioPercent,
        long decidedClaims,
        long approvedOrSettledClaims,
        long rejectedClaims,
        BigDecimal approvalRatePercent
) {
}
