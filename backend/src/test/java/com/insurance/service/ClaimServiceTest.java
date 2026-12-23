package com.insurance.service;

import com.insurance.dto.request.ClaimCreateRequest;
import com.insurance.dto.request.ClaimStatusUpdateRequest;
import com.insurance.dto.response.ClaimResponse;
import com.insurance.entity.AppUser;
import com.insurance.entity.Claim;
import com.insurance.entity.ClaimStatus;
import com.insurance.entity.ClaimType;
import com.insurance.entity.InsurancePlan;
import com.insurance.entity.Nominee;
import com.insurance.entity.Policy;
import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.entity.Role;
import com.insurance.exception.BadRequestException;
import com.insurance.exception.ForbiddenException;
import com.insurance.mapper.ClaimMapper;
import com.insurance.repository.ClaimRepository;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClaimServiceTest {

    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private PolicyRepository policyRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NomineeRepository nomineeRepository;
    @Mock
    private ReferenceGenerator referenceGenerator;
    @Mock
    private AuditService auditService;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private ClaimService claimService;

    private AppUser customer;
    private AppUser agent;
    private Policy policy;

    @BeforeEach
    void setUp() {
        claimService = new ClaimService(claimRepository, policyRepository, userRepository, nomineeRepository,
                new ClaimMapper(), referenceGenerator, auditService, currentUserProvider, new SortParser());

        customer = new AppUser("Rohan Customer", "customer@insurance.local", "hash", Role.CUSTOMER, null, LocalDate.of(1994, 3, 10));
        customer.setId(3L);
        agent = new AppUser("Neha Agent", "agent@insurance.local", "hash", Role.AGENT, null, LocalDate.of(1992, 8, 22));
        agent.setId(2L);

        InsurancePlan plan = new InsurancePlan();
        plan.setId(3L);
        plan.setPlanCode("HEALTH-FAMILY-CARE");
        plan.setName("Health Family Care");
        plan.setCategory(PolicyCategory.HEALTH);

        policy = new Policy();
        policy.setId(1L);
        policy.setPolicyNumber("POL-2026-TEST01");
        policy.setCustomer(customer);
        policy.setPlan(plan);
        policy.setStatus(PolicyStatus.ACTIVE);
        policy.setCoverageAmount(new BigDecimal("500000.00"));
        policy.setStartDate(LocalDate.now().minusDays(30));
        policy.setEndDate(LocalDate.now().plusYears(1));
    }

    private static AuthUser customerAuth() {
        return new AuthUser(3L, "customer@insurance.local", Role.CUSTOMER);
    }

    private static AuthUser agentAuth() {
        return new AuthUser(2L, "agent@insurance.local", Role.AGENT);
    }

    private Claim existingClaim(ClaimStatus status) {
        Claim claim = new Claim();
        claim.setId(7L);
        claim.setClaimNumber("CLM-2026-TEST01");
        claim.setPolicy(policy);
        claim.setCustomer(customer);
        claim.setClaimType(ClaimType.HOSPITALIZATION);
        claim.setIncidentDate(LocalDate.now().minusDays(2));
        claim.setDescription("Hospital admission for fever");
        claim.setClaimedAmount(new BigDecimal("20000.00"));
        claim.setStatus(status);
        claim.setSubmittedAt(java.time.LocalDateTime.now().minusDays(1));
        return claim;
    }

    /** Stubs needed by every submit() path: caller, policy, and no nominees. */
    private void stubSubmitPreconditions() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(1L)).thenReturn(List.of());
        when(nomineeRepository.countByPolicyId(1L)).thenReturn(0L);
    }

    /** Stubs needed only when submit() passes validation and saves a claim. */
    private void stubClaimSave() {
        when(referenceGenerator.claimNumber(anyInt())).thenReturn("CLM-2026-NEW001");
        when(claimRepository.existsByClaimNumber("CLM-2026-NEW001")).thenReturn(false);
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> {
            Claim c = inv.getArgument(0);
            c.setId(11L);
            c.setSubmittedAt(java.time.LocalDateTime.now());
            return c;
        });
    }

    private static ClaimCreateRequest claimRequest(String amount) {
        return new ClaimCreateRequest(1L, ClaimType.HOSPITALIZATION, LocalDate.now(), "Hospital admission for fever", new BigDecimal(amount));
    }

    @Test
    void customerSubmitsClaimOnActivePolicy() {
        stubSubmitPreconditions();
        stubClaimSave();

        ClaimResponse response = claimService.submit(claimRequest("20000"));

        ArgumentCaptor<Claim> captor = ArgumentCaptor.forClass(Claim.class);
        verify(claimRepository).save(captor.capture());
        Claim saved = captor.getValue();
        assertEquals("CLM-2026-NEW001", saved.getClaimNumber());
        assertEquals(ClaimStatus.SUBMITTED, saved.getStatus());
        assertEquals(0, new BigDecimal("20000.00").compareTo(saved.getClaimedAmount()));
        assertNull(saved.getApprovedAmount());
        assertEquals(ClaimStatus.SUBMITTED, response.status());
        assertEquals("POL-2026-TEST01", response.policyNumber());
        verify(auditService).record(eq(customerAuth()), eq("CLAIM_SUBMITTED"), eq("CLAIM"), eq(11L), anyString());
    }

    @Test
    void claimOnLapsedPolicyIsRejected() {
        policy.setStatus(PolicyStatus.LAPSED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> claimService.submit(claimRequest("20000")));

        assertTrue(ex.getMessage().contains("is LAPSED"));
        assertTrue(ex.getMessage().contains("Only ACTIVE policies"));
        verify(claimRepository, never()).save(any());
    }

    @Test
    void claimOnCancelledPolicyIsRejected() {
        policy.setStatus(PolicyStatus.CANCELLED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        assertThrows(BadRequestException.class, () -> claimService.submit(claimRequest("20000")));
    }

    @Test
    void claimOnExpiredCoverPeriodIsRejected() {
        policy.setEndDate(LocalDate.now().minusDays(1));
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> claimService.submit(claimRequest("20000")));
        assertTrue(ex.getMessage().contains("cover period"));
    }

    @Test
    void claimForAnotherCustomersPolicyIsForbidden() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthUser(99L, "other@example.com", Role.CUSTOMER));
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        ForbiddenException ex = assertThrows(ForbiddenException.class, () -> claimService.submit(claimRequest("20000")));
        assertTrue(ex.getMessage().contains("own policies"));
    }

    @Test
    void claimAboveCoverageAmountIsRejected() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> claimService.submit(claimRequest("600000")));

        assertTrue(ex.getMessage().contains("cannot exceed the policy coverage amount"));
    }

    @Test
    void claimBeforePolicyStartDateIsRejected() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));
        ClaimCreateRequest request = new ClaimCreateRequest(1L, ClaimType.ACCIDENT, LocalDate.now().minusDays(60), "Old accident", new BigDecimal("1000"));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> claimService.submit(request));
        assertTrue(ex.getMessage().contains("before the policy start date"));
    }

    @Test
    void claimWithNomineesTotallingLessThanHundredPercentIsRejected() {
        stubSubmitPreconditions();
        Nominee nominee = new Nominee();
        nominee.setId(1L);
        nominee.setPolicy(policy);
        nominee.setName("Meera Raut");
        nominee.setSharePercent(new BigDecimal("60.00"));
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(1L)).thenReturn(List.of(nominee));
        when(nomineeRepository.countByPolicyId(1L)).thenReturn(1L);

        BadRequestException ex = assertThrows(BadRequestException.class, () -> claimService.submit(claimRequest("20000")));

        assertTrue(ex.getMessage().contains("Nominee shares must total exactly 100%"));
        assertTrue(ex.getMessage().contains("Current total is 60%"));
        verify(claimRepository, never()).save(any());
    }

    @Test
    void claimWithNomineesTotallingHundredPercentIsAccepted() {
        stubSubmitPreconditions();
        stubClaimSave();
        Nominee first = new Nominee();
        first.setId(1L);
        first.setSharePercent(new BigDecimal("60.00"));
        Nominee second = new Nominee();
        second.setId(2L);
        second.setSharePercent(new BigDecimal("40.00"));
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(1L)).thenReturn(List.of(first, second));
        when(nomineeRepository.countByPolicyId(1L)).thenReturn(2L);

        ClaimResponse response = claimService.submit(claimRequest("20000"));
        assertEquals(ClaimStatus.SUBMITTED, response.status());
    }

    @Test
    void agentStartsReview() {
        Claim claim = existingClaim(ClaimStatus.SUBMITTED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));
        when(userRepository.findById(2L)).thenReturn(Optional.of(agent));
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));

        ClaimResponse response = claimService.updateStatus(7L, new ClaimStatusUpdateRequest(ClaimStatus.UNDER_REVIEW, null, "Checking documents"));

        assertEquals(ClaimStatus.UNDER_REVIEW, response.status());
        assertEquals("Neha Agent", response.reviewerName());
        assertEquals("Checking documents", response.reviewRemarks());
        verify(auditService).record(eq(agentAuth()), eq("CLAIM_UNDER_REVIEW"), eq("CLAIM"), eq(7L), anyString());
    }

    @Test
    void agentApprovesClaimWithAmountWithinClaimedAmount() {
        Claim claim = existingClaim(ClaimStatus.UNDER_REVIEW);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));
        when(userRepository.findById(2L)).thenReturn(Optional.of(agent));
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));

        ClaimResponse response = claimService.updateStatus(7L,
                new ClaimStatusUpdateRequest(ClaimStatus.APPROVED, new BigDecimal("18000.00"), "Approved after documents"));

        assertEquals(ClaimStatus.APPROVED, response.status());
        assertEquals(new BigDecimal("18000.00"), response.approvedAmount());
        assertEquals("Approved after documents", response.reviewRemarks());
        verify(auditService).record(eq(agentAuth()), eq("CLAIM_APPROVED"), eq("CLAIM"), eq(7L), anyString());
    }

    @Test
    void approvalRequiresApprovedAmount() {
        Claim claim = existingClaim(ClaimStatus.UNDER_REVIEW);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));
        when(userRepository.findById(2L)).thenReturn(Optional.of(agent));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> claimService.updateStatus(7L, new ClaimStatusUpdateRequest(ClaimStatus.APPROVED, null, null)));

        assertTrue(ex.getMessage().contains("Approved amount is required"));
    }

    @Test
    void approvalAmountCannotExceedClaimedAmount() {
        Claim claim = existingClaim(ClaimStatus.UNDER_REVIEW);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));
        when(userRepository.findById(2L)).thenReturn(Optional.of(agent));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> claimService.updateStatus(7L,
                new ClaimStatusUpdateRequest(ClaimStatus.APPROVED, new BigDecimal("25000.00"), null)));

        assertTrue(ex.getMessage().contains("cannot exceed the claimed amount"));
    }

    @Test
    void claimCannotBeApprovedDirectlyFromSubmitted() {
        Claim claim = existingClaim(ClaimStatus.SUBMITTED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));
        when(userRepository.findById(2L)).thenReturn(Optional.of(agent));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> claimService.updateStatus(7L,
                new ClaimStatusUpdateRequest(ClaimStatus.APPROVED, new BigDecimal("1000.00"), null)));

        assertTrue(ex.getMessage().contains("must be UNDER_REVIEW"));
    }

    @Test
    void rejectionRequiresRemarks() {
        Claim claim = existingClaim(ClaimStatus.UNDER_REVIEW);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));
        when(userRepository.findById(2L)).thenReturn(Optional.of(agent));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> claimService.updateStatus(7L,
                new ClaimStatusUpdateRequest(ClaimStatus.REJECTED, null, "  ")));

        assertTrue(ex.getMessage().contains("Remarks are required"));
    }

    @Test
    void rejectionStoresRemarks() {
        Claim claim = existingClaim(ClaimStatus.UNDER_REVIEW);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));
        when(userRepository.findById(2L)).thenReturn(Optional.of(agent));
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));

        ClaimResponse response = claimService.updateStatus(7L,
                new ClaimStatusUpdateRequest(ClaimStatus.REJECTED, null, "Incident predates the policy"));

        assertEquals(ClaimStatus.REJECTED, response.status());
        assertEquals("Incident predates the policy", response.reviewRemarks());
        assertNull(response.approvedAmount());
        verify(auditService).record(eq(agentAuth()), eq("CLAIM_REJECTED"), eq("CLAIM"), eq(7L), anyString());
    }

    @Test
    void claimCannotBeSettledThroughStatusEndpoint() {
        Claim claim = existingClaim(ClaimStatus.APPROVED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));
        when(userRepository.findById(2L)).thenReturn(Optional.of(agent));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> claimService.updateStatus(7L,
                new ClaimStatusUpdateRequest(ClaimStatus.SETTLED, null, null)));

        assertTrue(ex.getMessage().contains("CLAIM_SETTLEMENT payment"));
    }

    @Test
    void markSettledMovesApprovedClaimToSettled() {
        Claim claim = existingClaim(ClaimStatus.APPROVED);
        claim.setApprovedAmount(new BigDecimal("18000.00"));

        claimService.markSettled(claim, agentAuth());

        assertEquals(ClaimStatus.SETTLED, claim.getStatus());
        assertEquals(true, claim.getSettledAt() != null);
        verify(claimRepository).save(claim);
        verify(auditService).record(eq(agentAuth()), eq("CLAIM_SETTLED"), eq("CLAIM"), eq(7L), anyString());
    }

    @Test
    void customerCannotReadAnotherCustomersClaim() {
        Claim claim = existingClaim(ClaimStatus.SUBMITTED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthUser(99L, "other@example.com", Role.CUSTOMER));
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));

        assertThrows(ForbiddenException.class, () -> claimService.get(7L));
    }
}
