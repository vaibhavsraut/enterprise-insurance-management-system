package com.insurance.service;

import com.insurance.config.AppProperties;
import com.insurance.dto.response.ClaimsReport;
import com.insurance.dto.response.DashboardSummary;
import com.insurance.dto.response.MonthlyReport;
import com.insurance.dto.response.PolicyMixReport;
import com.insurance.entity.AppUser;
import com.insurance.entity.ClaimStatus;
import com.insurance.entity.InsurancePlan;
import com.insurance.entity.PaymentType;
import com.insurance.entity.Policy;
import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.entity.Role;
import com.insurance.exception.BadRequestException;
import com.insurance.repository.ClaimRepository;
import com.insurance.repository.MonthlyTotalProjection;
import com.insurance.repository.PaymentRepository;
import com.insurance.repository.PolicyMixProjection;
import com.insurance.repository.PolicyRepository;
import com.insurance.repository.StatusCountProjection;
import com.insurance.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private PolicyRepository policyRepository;
    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private UserRepository userRepository;

    private DashboardService dashboardService;

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardService(policyRepository, claimRepository, paymentRepository, userRepository, new AppProperties());
    }

    private record StatusCount(String status, long count) implements StatusCountProjection {
        @Override
        public String getStatus() {
            return status;
        }

        @Override
        public long getCount() {
            return count;
        }
    }

    private record MonthlyTotal(String month, BigDecimal total) implements MonthlyTotalProjection {
        @Override
        public String getMonth() {
            return month;
        }

        @Override
        public BigDecimal getTotal() {
            return total;
        }
    }

    private record Mix(PolicyCategory category, long count, BigDecimal premiumTotal) implements PolicyMixProjection {
        @Override
        public PolicyCategory getCategory() {
            return category;
        }

        @Override
        public long getCount() {
            return count;
        }

        @Override
        public BigDecimal getPremiumTotal() {
            return premiumTotal;
        }
    }

    @Test
    void summaryAggregatesRepositoryNumbers() {
        AppUser customer = new AppUser("Rohan Customer", "customer@insurance.local", "hash", Role.CUSTOMER, null, LocalDate.of(1994, 3, 10));
        InsurancePlan plan = new InsurancePlan();
        plan.setName("Health Family Care");
        plan.setCategory(PolicyCategory.HEALTH);
        Policy policy = new Policy();
        policy.setId(5L);
        policy.setPolicyNumber("POL-2026-ABC123");
        policy.setCustomer(customer);
        policy.setPlan(plan);
        policy.setStatus(PolicyStatus.ACTIVE);
        policy.setNextDueDate(LocalDate.now().plusDays(10));
        policy.setAnnualPremium(new BigDecimal("11534.50"));

        when(claimRepository.countGroupedByStatus()).thenReturn(List.of(
                new StatusCount("SUBMITTED", 2),
                new StatusCount("UNDER_REVIEW", 1),
                new StatusCount("SETTLED", 3)));
        when(policyRepository.findByStatusAndNextDueDateBetweenOrderByNextDueDateAsc(eq(PolicyStatus.ACTIVE), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(policy));
        when(policyRepository.count()).thenReturn(10L);
        when(policyRepository.countByStatus(PolicyStatus.ACTIVE)).thenReturn(6L);
        when(policyRepository.countByStatus(PolicyStatus.LAPSED)).thenReturn(2L);
        when(policyRepository.countByStatus(PolicyStatus.CANCELLED)).thenReturn(1L);
        when(policyRepository.countByStatus(PolicyStatus.EXPIRED)).thenReturn(1L);
        when(userRepository.countByRole(Role.CUSTOMER)).thenReturn(4L);
        when(paymentRepository.sumAmountByType(PaymentType.PREMIUM)).thenReturn(new BigDecimal("125000.00"));
        when(paymentRepository.sumAmountByType(PaymentType.CLAIM_SETTLEMENT)).thenReturn(new BigDecimal("40000.00"));
        when(claimRepository.count()).thenReturn(6L);
        when(policyRepository.findPolicyMix()).thenReturn(List.of(
                new Mix(PolicyCategory.LIFE, 4, new BigDecimal("60000.00")),
                new Mix(PolicyCategory.MOTOR, 6, new BigDecimal("65000.00"))));

        DashboardSummary summary = dashboardService.getSummary();

        assertEquals(LocalDate.now(), summary.asOfDate());
        assertEquals(30, summary.renewalWindowDays());
        assertEquals(10L, summary.totalPolicies());
        assertEquals(6L, summary.activePolicies());
        assertEquals(2L, summary.lapsedPolicies());
        assertEquals(1L, summary.cancelledPolicies());
        assertEquals(1L, summary.expiredPolicies());
        assertEquals(4L, summary.totalCustomers());
        assertEquals(new BigDecimal("125000.00"), summary.premiumCollected());
        assertEquals(new BigDecimal("40000.00"), summary.claimsSettled());
        assertEquals(3L, summary.pendingClaims(), "SUBMITTED + UNDER_REVIEW");
        assertEquals(6L, summary.totalClaims());
        assertEquals(5, summary.claimsByStatus().size(), "all claim statuses are present, zero filled");
        assertEquals(0L, summary.claimsByStatus().get("APPROVED"));
        assertEquals(3L, summary.claimsByStatus().get("SETTLED"));
        assertEquals(3, summary.policyMix().size());
        assertEquals(0L, summary.policyMix().stream().filter(m -> m.category() == PolicyCategory.HEALTH).findFirst().orElseThrow().policyCount());
        assertEquals(1, summary.upcomingRenewals().size());
        assertEquals("POL-2026-ABC123", summary.upcomingRenewals().get(0).policyNumber());
        assertEquals("Rohan Customer", summary.upcomingRenewals().get(0).customerName());
    }

    @Test
    void monthlyReportZeroFillsMonthsAndSumsTotals() {
        YearMonth now = YearMonth.now();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM");
        YearMonth previous = now.minusMonths(1);
        YearMonth twoAgo = now.minusMonths(2);
        when(paymentRepository.monthlyPremiumTotals(twoAgo.atDay(1))).thenReturn(List.of(
                new MonthlyTotal(fmt.format(twoAgo), new BigDecimal("10000.00")),
                new MonthlyTotal(fmt.format(now), new BigDecimal("15000.00"))));
        when(paymentRepository.monthlySettlementTotals(twoAgo.atDay(1))).thenReturn(List.of(
                new MonthlyTotal(fmt.format(previous), new BigDecimal("5000.00"))));

        MonthlyReport report = dashboardService.monthlyReport(3);

        assertEquals(3, report.months());
        assertEquals(fmt.format(twoAgo), report.fromMonth());
        assertEquals(fmt.format(now), report.toMonth());
        assertEquals(3, report.points().size());
        assertEquals(new BigDecimal("10000.00"), report.points().get(0).premiumCollected());
        assertEquals(BigDecimal.ZERO, report.points().get(1).premiumCollected());
        assertEquals(new BigDecimal("5000.00"), report.points().get(1).claimsSettled());
        assertEquals(new BigDecimal("15000.00"), report.points().get(2).premiumCollected());
        assertEquals(fmt.format(now), report.points().get(2).month());
        assertEquals(new BigDecimal("25000.00"), report.totalPremiumCollected());
        assertEquals(new BigDecimal("5000.00"), report.totalClaimsSettled());
    }

    @Test
    void monthlyReportRejectsOutOfRangeMonths() {
        assertThrows(BadRequestException.class, () -> dashboardService.monthlyReport(0));
        assertThrows(BadRequestException.class, () -> dashboardService.monthlyReport(25));
    }

    @Test
    void claimsReportComputesRatioAndApprovalRate() {
        when(claimRepository.countGroupedByStatus()).thenReturn(List.of(
                new StatusCount("SUBMITTED", 2),
                new StatusCount("UNDER_REVIEW", 1),
                new StatusCount("APPROVED", 1),
                new StatusCount("REJECTED", 1),
                new StatusCount("SETTLED", 2)));
        when(claimRepository.sumClaimedAmount()).thenReturn(new BigDecimal("100000.00"));
        when(claimRepository.sumApprovedAmount(anyCollection())).thenReturn(new BigDecimal("60000.00"), new BigDecimal("50000.00"));
        when(claimRepository.count()).thenReturn(7L);

        ClaimsReport report = dashboardService.claimsReport();

        assertEquals(7L, report.totalClaims());
        assertEquals(5, report.claimsByStatus().size());
        assertEquals(new BigDecimal("100000.00"), report.totalClaimedAmount());
        assertEquals(new BigDecimal("60000.00"), report.totalApprovedAmount());
        assertEquals(new BigDecimal("50000.00"), report.totalSettledAmount());
        assertEquals(new BigDecimal("50.00"), report.claimsRatioPercent(), "settled / claimed x 100");
        assertEquals(4L, report.decidedClaims(), "APPROVED + SETTLED + REJECTED");
        assertEquals(3L, report.approvedOrSettledClaims());
        assertEquals(1L, report.rejectedClaims());
        assertEquals(new BigDecimal("75.00"), report.approvalRatePercent());
    }

    @Test
    void claimsReportIsZeroSafe() {
        when(claimRepository.countGroupedByStatus()).thenReturn(List.of());
        when(claimRepository.sumClaimedAmount()).thenReturn(BigDecimal.ZERO);
        when(claimRepository.sumApprovedAmount(anyCollection())).thenReturn(BigDecimal.ZERO);
        when(claimRepository.count()).thenReturn(0L);

        ClaimsReport report = dashboardService.claimsReport();

        assertEquals(new BigDecimal("0.00"), report.claimsRatioPercent());
        assertEquals(new BigDecimal("0.00"), report.approvalRatePercent());
        assertEquals(0L, report.claimsByStatus().get(ClaimStatus.SUBMITTED.name()));
    }

    @Test
    void policyMixReportAddsMissingCategoriesAndTotalsPremium() {
        when(policyRepository.findPolicyMix()).thenReturn(List.of(
                new Mix(PolicyCategory.LIFE, 4, new BigDecimal("60000.00")),
                new Mix(PolicyCategory.HEALTH, 2, new BigDecimal("25000.00"))));
        when(policyRepository.count()).thenReturn(6L);

        PolicyMixReport report = dashboardService.policyMixReport();

        assertEquals(6L, report.totalPolicies());
        assertEquals(new BigDecimal("85000.00"), report.annualisedPremium());
        assertEquals(3, report.mix().size());
        assertEquals(mixCount(report, PolicyCategory.MOTOR), 0L);
        assertEquals(mixCount(report, PolicyCategory.LIFE), 4L);
        assertTrue(report.mix().stream().anyMatch(m -> m.category() == PolicyCategory.MOTOR && m.annualisedPremium().compareTo(BigDecimal.ZERO) == 0));
    }

    private static long mixCount(PolicyMixReport report, PolicyCategory category) {
        return report.mix().stream().filter(m -> m.category() == category).findFirst().orElseThrow().policyCount();
    }
}
