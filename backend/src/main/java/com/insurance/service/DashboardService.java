package com.insurance.service;

import com.insurance.config.AppProperties;
import com.insurance.dto.response.CategoryMix;
import com.insurance.dto.response.ClaimsReport;
import com.insurance.dto.response.DashboardSummary;
import com.insurance.dto.response.MonthlyPremiumPoint;
import com.insurance.dto.response.MonthlyReport;
import com.insurance.dto.response.PolicyMixReport;
import com.insurance.dto.response.UpcomingRenewalResponse;
import com.insurance.entity.ClaimStatus;
import com.insurance.entity.PaymentType;
import com.insurance.entity.Policy;
import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.entity.Role;
import com.insurance.exception.BadRequestException;
import com.insurance.repository.ClaimRepository;
import com.insurance.repository.MonthlyTotalProjection;
import com.insurance.repository.PaymentRepository;
import com.insurance.repository.PolicyRepository;
import com.insurance.repository.PolicyMixProjection;
import com.insurance.repository.StatusCountProjection;
import com.insurance.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Dashboard counters and report queries. All numbers come from SQL aggregation. */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final int MAX_REPORT_MONTHS = 24;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final PolicyRepository policyRepository;
    private final ClaimRepository claimRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final AppProperties appProperties;

    @Transactional(readOnly = true)
    public DashboardSummary getSummary() {
        LocalDate today = LocalDate.now();
        int windowDays = appProperties.getDashboard().getRenewalWindowDays();

        Map<String, Long> claimsByStatus = new LinkedHashMap<>();
        for (StatusCountProjection row : claimRepository.countGroupedByStatus()) {
            claimsByStatus.put(row.getStatus(), row.getCount());
        }
        Map<String, Long> fullClaimsByStatus = zeroFilled(ClaimStatus.values(), claimsByStatus);

        long pendingClaims = claimsByStatus.getOrDefault(ClaimStatus.SUBMITTED.name(), 0L)
                + claimsByStatus.getOrDefault(ClaimStatus.UNDER_REVIEW.name(), 0L);

        List<UpcomingRenewalResponse> renewals = policyRepository
                .findByStatusAndNextDueDateBetweenOrderByNextDueDateAsc(PolicyStatus.ACTIVE, today, today.plusDays(windowDays))
                .stream()
                .map(this::toRenewal)
                .toList();

        return new DashboardSummary(
                today,
                windowDays,
                policyRepository.count(),
                policyRepository.countByStatus(PolicyStatus.ACTIVE),
                policyRepository.countByStatus(PolicyStatus.LAPSED),
                policyRepository.countByStatus(PolicyStatus.CANCELLED),
                policyRepository.countByStatus(PolicyStatus.EXPIRED),
                userRepository.countByRole(Role.CUSTOMER),
                paymentRepository.sumAmountByType(PaymentType.PREMIUM),
                paymentRepository.sumAmountByType(PaymentType.CLAIM_SETTLEMENT),
                claimRepository.count(),
                pendingClaims,
                fullClaimsByStatus,
                policyMix(),
                renewals);
    }

    /** Monthly premium collection and claim settlements for the last N months, including empty months. */
    @Transactional(readOnly = true)
    public MonthlyReport monthlyReport(int months) {
        if (months < 1 || months > MAX_REPORT_MONTHS) {
            throw new BadRequestException("months must be between 1 and " + MAX_REPORT_MONTHS);
        }
        YearMonth current = YearMonth.now();
        YearMonth first = current.minusMonths(months - 1L);
        LocalDate fromDate = first.atDay(1);

        Map<String, BigDecimal> premiums = paymentRepository.monthlyPremiumTotals(fromDate).stream()
                .collect(Collectors.toMap(MonthlyTotalProjection::getMonth, MonthlyTotalProjection::getTotal));
        Map<String, BigDecimal> settlements = paymentRepository.monthlySettlementTotals(fromDate).stream()
                .collect(Collectors.toMap(MonthlyTotalProjection::getMonth, MonthlyTotalProjection::getTotal));

        List<MonthlyPremiumPoint> points = new ArrayList<>();
        BigDecimal totalPremium = BigDecimal.ZERO;
        BigDecimal totalSettlements = BigDecimal.ZERO;
        for (int i = 0; i < months; i++) {
            YearMonth ym = first.plusMonths(i);
            String key = MONTH_FORMAT.format(ym);
            BigDecimal premium = premiums.getOrDefault(key, BigDecimal.ZERO);
            BigDecimal settled = settlements.getOrDefault(key, BigDecimal.ZERO);
            points.add(new MonthlyPremiumPoint(key, premium, settled));
            totalPremium = totalPremium.add(premium);
            totalSettlements = totalSettlements.add(settled);
        }

        return new MonthlyReport(months, MONTH_FORMAT.format(first), MONTH_FORMAT.format(current),
                points, totalPremium, totalSettlements);
    }

    @Transactional(readOnly = true)
    public ClaimsReport claimsReport() {
        Map<String, Long> grouped = new LinkedHashMap<>();
        for (StatusCountProjection row : claimRepository.countGroupedByStatus()) {
            grouped.put(row.getStatus(), row.getCount());
        }
        Map<String, Long> byStatus = zeroFilled(ClaimStatus.values(), grouped);

        BigDecimal totalClaimed = claimRepository.sumClaimedAmount();
        BigDecimal totalApproved = claimRepository.sumApprovedAmount(List.of(ClaimStatus.APPROVED, ClaimStatus.SETTLED));
        BigDecimal totalSettled = claimRepository.sumApprovedAmount(List.of(ClaimStatus.SETTLED));

        long approvedOrSettledClaims = byStatus.get(ClaimStatus.APPROVED.name()) + byStatus.get(ClaimStatus.SETTLED.name());
        long rejectedClaims = byStatus.get(ClaimStatus.REJECTED.name());
        long decidedClaims = approvedOrSettledClaims + rejectedClaims;

        BigDecimal claimsRatio = percent(totalSettled, totalClaimed);
        BigDecimal approvalRate = percent(BigDecimal.valueOf(approvedOrSettledClaims), BigDecimal.valueOf(decidedClaims));

        return new ClaimsReport(claimRepository.count(), byStatus, totalClaimed, totalApproved, totalSettled,
                claimsRatio, decidedClaims, approvedOrSettledClaims, rejectedClaims, approvalRate);
    }

    @Transactional(readOnly = true)
    public PolicyMixReport policyMixReport() {
        List<CategoryMix> mix = policyMix();
        BigDecimal annualised = mix.stream()
                .map(CategoryMix::annualisedPremium)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PolicyMixReport(policyRepository.count(), annualised, mix);
    }

    private List<CategoryMix> policyMix() {
        Map<PolicyCategory, PolicyMixProjection> byCategory = policyRepository.findPolicyMix().stream()
                .collect(Collectors.toMap(PolicyMixProjection::getCategory, Function.identity()));
        List<CategoryMix> mix = new ArrayList<>();
        for (PolicyCategory category : PolicyCategory.values()) {
            PolicyMixProjection row = byCategory.get(category);
            mix.add(new CategoryMix(category,
                    row == null ? 0L : row.getCount(),
                    row == null ? BigDecimal.ZERO : row.getPremiumTotal()));
        }
        return mix;
    }

    private UpcomingRenewalResponse toRenewal(Policy policy) {
        return new UpcomingRenewalResponse(
                policy.getId(),
                policy.getPolicyNumber(),
                policy.getCustomer().getFullName(),
                policy.getPlan().getName(),
                policy.getPlan().getCategory(),
                policy.getStatus(),
                policy.getNextDueDate(),
                policy.getAnnualPremium());
    }

    private static Map<String, Long> zeroFilled(ClaimStatus[] statuses, Map<String, Long> counts) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (ClaimStatus status : statuses) {
            result.put(status.name(), counts.getOrDefault(status.name(), 0L));
        }
        return result;
    }

    private static BigDecimal percent(BigDecimal numerator, BigDecimal denominator) {
        if (denominator == null || denominator.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return numerator.multiply(HUNDRED).divide(denominator, 2, RoundingMode.HALF_UP);
    }
}
