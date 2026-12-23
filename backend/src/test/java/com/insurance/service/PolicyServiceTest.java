package com.insurance.service;

import com.insurance.config.AppProperties;
import com.insurance.dto.request.PolicyCreateRequest;
import com.insurance.dto.response.PolicyDetail;
import com.insurance.entity.AppUser;
import com.insurance.entity.InsurancePlan;
import com.insurance.entity.Nominee;
import com.insurance.entity.Policy;
import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.entity.RiskLevel;
import com.insurance.entity.Role;
import com.insurance.exception.BadRequestException;
import com.insurance.exception.ForbiddenException;
import com.insurance.exception.ResourceNotFoundException;
import com.insurance.mapper.PolicyMapper;
import com.insurance.repository.InsurancePlanRepository;
import com.insurance.repository.NomineeRepository;
import com.insurance.repository.PolicyRepository;
import com.insurance.repository.UserRepository;
import com.insurance.security.AuthUser;
import com.insurance.security.CurrentUserProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PolicyServiceTest {

    @Mock
    private PolicyRepository policyRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private InsurancePlanRepository planRepository;
    @Mock
    private NomineeRepository nomineeRepository;
    @Mock
    private ReferenceGenerator referenceGenerator;
    @Mock
    private AuditService auditService;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private PolicyService policyService;

    private AppUser customer;
    private InsurancePlan healthPlan;

    @BeforeEach
    void setUp() {
        AppProperties properties = new AppProperties();
        properties.getPremium().setTaxPercent(new BigDecimal("18"));
        policyService = new PolicyService(policyRepository, userRepository, planRepository, nomineeRepository,
                new PremiumCalculator(properties), referenceGenerator, new PolicyMapper(), auditService,
                currentUserProvider, new SortParser());

        customer = new AppUser("Rohan Customer", "customer@insurance.local", "hash", Role.CUSTOMER, "+91-9000000003", LocalDate.of(1994, 3, 10));
        customer.setId(3L);

        healthPlan = new InsurancePlan();
        healthPlan.setId(3L);
        healthPlan.setPlanCode("HEALTH-FAMILY-CARE");
        healthPlan.setName("Health Family Care");
        healthPlan.setCategory(PolicyCategory.HEALTH);
        healthPlan.setBasePremium(new BigDecimal("8500.00"));
        healthPlan.setMinCoverage(new BigDecimal("200000.00"));
        healthPlan.setMaxCoverage(new BigDecimal("2000000.00"));
        healthPlan.setMinAge(18);
        healthPlan.setMaxAge(65);
        healthPlan.setMinTermYears(1);
        healthPlan.setMaxTermYears(5);
        healthPlan.setActive(true);
    }

    private static AuthUser customerAuth() {
        return new AuthUser(3L, "customer@insurance.local", Role.CUSTOMER);
    }

    private void stubSave() {
        when(policyRepository.save(any(Policy.class))).thenAnswer(inv -> {
            Policy p = inv.getArgument(0);
            p.setId(10L);
            return p;
        });
    }

    private static Nominee nominee(Policy policy, long id, String name, String share) {
        Nominee nominee = new Nominee();
        nominee.setId(id);
        nominee.setPolicy(policy);
        nominee.setName(name);
        nominee.setRelationship("Mother");
        nominee.setSharePercent(new BigDecimal(share));
        return nominee;
    }

    @Test
    void customerIssuesPolicyAndStoresPremiumSnapshot() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(planRepository.findById(3L)).thenReturn(Optional.of(healthPlan));
        when(referenceGenerator.policyNumber(LocalDate.now().getYear())).thenReturn("POL-2026-TEST01");
        when(policyRepository.existsByPolicyNumber("POL-2026-TEST01")).thenReturn(false);
        stubSave();

        PolicyCreateRequest request = new PolicyCreateRequest(3L, new BigDecimal("500000"), 1, RiskLevel.LOW, null, null);
        PolicyDetail detail = policyService.issue(request);

        ArgumentCaptor<Policy> captor = ArgumentCaptor.forClass(Policy.class);
        verify(policyRepository).save(captor.capture());
        Policy saved = captor.getValue();

        assertEquals("POL-2026-TEST01", saved.getPolicyNumber());
        assertEquals(PolicyStatus.ACTIVE, saved.getStatus());
        assertEquals(customer, saved.getCustomer());
        assertEquals(healthPlan, saved.getPlan());
        assertEquals(32, saved.getAgeAtIssue());
        assertEquals(new BigDecimal("8500.00"), saved.getBasePremium());
        assertEquals(new BigDecimal("1.150"), saved.getAgeFactor());
        assertEquals(new BigDecimal("1.0000"), saved.getCoverageFactor());
        assertEquals(new BigDecimal("9775.00"), saved.getGrossPremium());
        assertEquals(new BigDecimal("1759.50"), saved.getTaxAmount());
        assertEquals(new BigDecimal("11534.50"), saved.getAnnualPremium());
        assertEquals(LocalDate.now(), saved.getStartDate());
        assertEquals(LocalDate.now().plusYears(1).minusDays(1), saved.getEndDate());
        assertEquals(saved.getEndDate(), saved.getNextDueDate(), "a 1 year policy is due at the end of its term");

        assertEquals("POL-2026-TEST01", detail.policyNumber());
        assertEquals(new BigDecimal("11534.50"), detail.premiumBreakdown().totalPremium());
        assertNotNull(detail.nominees());
        assertTrue(detail.nomineesComplete());
        verify(auditService).record(eq(customerAuth()), eq("POLICY_ISSUED"), eq("POLICY"), eq(10L), anyString());
    }

    @Test
    void nextDueDateIsOneYearAfterStartForMultiYearPolicies() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(planRepository.findById(3L)).thenReturn(Optional.of(healthPlan));
        when(referenceGenerator.policyNumber(anyInt())).thenReturn("POL-2026-TEST02");
        when(policyRepository.existsByPolicyNumber(anyString())).thenReturn(false);
        stubSave();

        policyService.issue(new PolicyCreateRequest(3L, new BigDecimal("500000"), 3, RiskLevel.LOW, LocalDate.now(), null));

        ArgumentCaptor<Policy> captor = ArgumentCaptor.forClass(Policy.class);
        verify(policyRepository).save(captor.capture());
        Policy saved = captor.getValue();
        assertEquals(LocalDate.now().plusYears(1), saved.getNextDueDate());
        assertEquals(LocalDate.now().plusYears(3).minusDays(1), saved.getEndDate());
        assertEquals(new BigDecimal("0.980"), saved.getTermFactor());
    }

    @Test
    void customerCannotIssuePolicyForAnotherCustomer() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());

        ForbiddenException ex = assertThrows(ForbiddenException.class, () -> policyService.issue(
                new PolicyCreateRequest(3L, new BigDecimal("500000"), 1, RiskLevel.LOW, null, 4L)));

        assertTrue(ex.getMessage().contains("only for themselves"));
        verify(policyRepository, never()).save(any());
    }

    @Test
    void staffMustPassCustomerId() {
        AuthUser agent = new AuthUser(2L, "agent@insurance.local", Role.AGENT);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agent);

        BadRequestException ex = assertThrows(BadRequestException.class, () -> policyService.issue(
                new PolicyCreateRequest(3L, new BigDecimal("500000"), 1, RiskLevel.LOW, null, null)));

        assertTrue(ex.getMessage().contains("customerId is required"));
    }

    @Test
    void staffCannotIssuePolicyForNonCustomer() {
        AuthUser agent = new AuthUser(2L, "agent@insurance.local", Role.AGENT);
        AppUser otherAgent = new AppUser("Neha Agent", "agent@insurance.local", "hash", Role.AGENT, null, LocalDate.of(1992, 8, 22));
        otherAgent.setId(4L);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agent);
        when(userRepository.findById(4L)).thenReturn(Optional.of(otherAgent));

        assertThrows(ResourceNotFoundException.class, () -> policyService.issue(
                new PolicyCreateRequest(3L, new BigDecimal("500000"), 1, RiskLevel.LOW, null, 4L)));
    }

    @Test
    void policyStartDateCannotBeInThePast() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(planRepository.findById(3L)).thenReturn(Optional.of(healthPlan));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> policyService.issue(
                new PolicyCreateRequest(3L, new BigDecimal("500000"), 1, RiskLevel.LOW, LocalDate.now().minusDays(1), null)));

        assertTrue(ex.getMessage().contains("cannot be in the past"));
    }

    @Test
    void coverageOutsidePlanRangeIsRejected() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(planRepository.findById(3L)).thenReturn(Optional.of(healthPlan));

        assertThrows(BadRequestException.class, () -> policyService.issue(
                new PolicyCreateRequest(3L, new BigDecimal("100000"), 1, RiskLevel.LOW, null, null)));
        verify(policyRepository, never()).save(any());
    }

    @Test
    void customerMustHaveDateOfBirth() {
        customer.setDateOfBirth(null);
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(planRepository.findById(3L)).thenReturn(Optional.of(healthPlan));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> policyService.issue(
                new PolicyCreateRequest(3L, new BigDecimal("500000"), 1, RiskLevel.LOW, null, null)));

        assertTrue(ex.getMessage().contains("date of birth"));
    }

    @Test
    void unknownPlanReturnsNotFound() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(planRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> policyService.issue(
                new PolicyCreateRequest(99L, new BigDecimal("500000"), 1, RiskLevel.LOW, null, null)));
    }

    @Test
    void statusLifecycleAllowsActiveToLapsedAndBack() {
        AuthUser agent = new AuthUser(2L, "agent@insurance.local", Role.AGENT);
        Policy policy = new Policy();
        policy.setId(10L);
        policy.setPolicyNumber("POL-2026-TEST01");
        policy.setCustomer(customer);
        policy.setPlan(healthPlan);
        policy.setStatus(PolicyStatus.ACTIVE);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agent);
        when(policyRepository.findWithDetailsById(10L)).thenReturn(Optional.of(policy));
        when(policyRepository.save(any(Policy.class))).thenAnswer(inv -> inv.getArgument(0));
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(10L)).thenReturn(List.of());

        PolicyDetail lapsed = policyService.updateStatus(10L, PolicyStatus.LAPSED);
        assertEquals(PolicyStatus.LAPSED, lapsed.status());

        PolicyDetail active = policyService.updateStatus(10L, PolicyStatus.ACTIVE);
        assertEquals(PolicyStatus.ACTIVE, active.status());
        verify(auditService, times(2)).record(eq(agent), eq("POLICY_STATUS_CHANGED"), eq("POLICY"), eq(10L), anyString());
    }

    @Test
    void cancelledPolicyCannotReturnToActive() {
        Policy policy = new Policy();
        policy.setId(10L);
        policy.setPolicyNumber("POL-2026-TEST01");
        policy.setCustomer(customer);
        policy.setPlan(healthPlan);
        policy.setStatus(PolicyStatus.CANCELLED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthUser(2L, "agent@insurance.local", Role.AGENT));
        when(policyRepository.findWithDetailsById(10L)).thenReturn(Optional.of(policy));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> policyService.updateStatus(10L, PolicyStatus.ACTIVE));

        assertEquals("Cannot change policy status from CANCELLED to ACTIVE", ex.getMessage());
        verify(policyRepository, never()).save(any());
    }

    @Test
    void sameStatusIsRejected() {
        Policy policy = new Policy();
        policy.setId(10L);
        policy.setPolicyNumber("POL-2026-TEST01");
        policy.setStatus(PolicyStatus.ACTIVE);
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthUser(2L, "agent@insurance.local", Role.AGENT));
        when(policyRepository.findWithDetailsById(10L)).thenReturn(Optional.of(policy));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> policyService.updateStatus(10L, PolicyStatus.ACTIVE));

        assertTrue(ex.getMessage().contains("already ACTIVE"));
    }

    @Test
    void customerCannotReadAnotherCustomersPolicy() {
        Policy policy = new Policy();
        policy.setId(10L);
        policy.setPolicyNumber("POL-2026-TEST01");
        policy.setCustomer(customer);
        policy.setPlan(healthPlan);
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthUser(99L, "other@example.com", Role.CUSTOMER));
        when(policyRepository.findWithDetailsById(10L)).thenReturn(Optional.of(policy));

        ForbiddenException ex = assertThrows(ForbiddenException.class, () -> policyService.get(10L));
        assertTrue(ex.getMessage().contains("own policies"));
    }

    @Test
    void missingPolicyReturnsNotFound() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(404L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> policyService.get(404L));
    }
}
