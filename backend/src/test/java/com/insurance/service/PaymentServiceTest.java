package com.insurance.service;

import com.insurance.dto.request.PaymentCreateRequest;
import com.insurance.dto.response.PaymentResponse;
import com.insurance.entity.AppUser;
import com.insurance.entity.Claim;
import com.insurance.entity.ClaimStatus;
import com.insurance.entity.ClaimType;
import com.insurance.entity.InsurancePlan;
import com.insurance.entity.Payment;
import com.insurance.entity.PaymentMethod;
import com.insurance.entity.PaymentType;
import com.insurance.entity.Policy;
import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.entity.Role;
import com.insurance.exception.BadRequestException;
import com.insurance.exception.ForbiddenException;
import com.insurance.mapper.PaymentMapper;
import com.insurance.repository.ClaimRepository;
import com.insurance.repository.PaymentRepository;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private PolicyRepository policyRepository;
    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ClaimService claimService;
    @Mock
    private ReferenceGenerator referenceGenerator;
    @Mock
    private AuditService auditService;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private PaymentService paymentService;

    private AppUser customer;
    private AppUser agent;
    private Policy policy;
    private Claim claim;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(paymentRepository, policyRepository, claimRepository, userRepository,
                claimService, new PaymentMapper(), referenceGenerator, auditService, currentUserProvider, new SortParser());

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
        policy.setAnnualPremium(new BigDecimal("11534.50"));
        policy.setCoverageAmount(new BigDecimal("500000.00"));
        policy.setStartDate(LocalDate.now().minusMonths(18));
        policy.setEndDate(LocalDate.now().plusMonths(18));
        policy.setNextDueDate(LocalDate.now().plusMonths(6));

        claim = new Claim();
        claim.setId(7L);
        claim.setClaimNumber("CLM-2026-TEST01");
        claim.setPolicy(policy);
        claim.setCustomer(customer);
        claim.setClaimType(ClaimType.HOSPITALIZATION);
        claim.setClaimedAmount(new BigDecimal("20000.00"));
        claim.setApprovedAmount(new BigDecimal("18000.00"));
        claim.setStatus(ClaimStatus.APPROVED);
    }

    private static AuthUser customerAuth() {
        return new AuthUser(3L, "customer@insurance.local", Role.CUSTOMER);
    }

    private static AuthUser agentAuth() {
        return new AuthUser(2L, "agent@insurance.local", Role.AGENT);
    }

    private void stubSave() {
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(20L);
            p.setCreatedAt(java.time.LocalDateTime.now());
            return p;
        });
    }

    @Test
    void customerRecordsPremiumPaymentAndNextDueDateMovesForward() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));
        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(referenceGenerator.receiptReference(LocalDate.now())).thenReturn("RCPT-20261223-ABC123");
        when(paymentRepository.existsByPaymentReference("RCPT-20261223-ABC123")).thenReturn(false);
        stubSave();

        PaymentResponse response = paymentService.record(new PaymentCreateRequest(
                PaymentType.PREMIUM, 1L, null, new BigDecimal("11534.50"), PaymentMethod.UPI, "First premium", null));

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        Payment saved = captor.getValue();
        assertEquals("RCPT-20261223-ABC123", saved.getPaymentReference());
        assertEquals(PaymentType.PREMIUM, saved.getPaymentType());
        assertEquals(new BigDecimal("11534.50"), saved.getAmount());
        assertEquals(PolicyStatus.ACTIVE, policy.getStatus());
        assertEquals(LocalDate.now().plusYears(1), policy.getNextDueDate());
        assertEquals("RCPT-20261223-ABC123", response.receiptReference());
        verify(policyRepository).save(policy);
        verify(auditService).record(eq(customerAuth()), eq("PREMIUM_PAYMENT_RECORDED"), eq("PAYMENT"), eq(20L), anyString());
    }

    @Test
    void premiumPaymentOnLapsedPolicyReactivatesIt() {
        policy.setStatus(PolicyStatus.LAPSED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));
        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(referenceGenerator.receiptReference(any(LocalDate.class))).thenReturn("RCPT-20261223-ABC124");
        when(paymentRepository.existsByPaymentReference(anyString())).thenReturn(false);
        stubSave();

        paymentService.record(new PaymentCreateRequest(
                PaymentType.PREMIUM, 1L, null, new BigDecimal("11534.50"), PaymentMethod.NET_BANKING, null, null));

        assertEquals(PolicyStatus.ACTIVE, policy.getStatus());
    }

    @Test
    void premiumAmountMustEqualAnnualPremium() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> paymentService.record(
                new PaymentCreateRequest(PaymentType.PREMIUM, 1L, null, new BigDecimal("1000.00"), PaymentMethod.UPI, null, null)));

        assertTrue(ex.getMessage().contains("must equal the policy annual premium of 11534.50"));
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void premiumPaymentOnCancelledPolicyIsRejected() {
        policy.setStatus(PolicyStatus.CANCELLED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> paymentService.record(
                new PaymentCreateRequest(PaymentType.PREMIUM, 1L, null, new BigDecimal("11534.50"), PaymentMethod.UPI, null, null)));

        assertTrue(ex.getMessage().contains("ACTIVE or LAPSED"));
    }

    @Test
    void customerCannotRecordClaimSettlement() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        ForbiddenException ex = assertThrows(ForbiddenException.class, () -> paymentService.record(
                new PaymentCreateRequest(PaymentType.CLAIM_SETTLEMENT, 1L, 7L, new BigDecimal("18000.00"), PaymentMethod.NET_BANKING, null, null)));

        assertTrue(ex.getMessage().contains("Only agents or admins"));
    }

    @Test
    void agentSettlesApprovedClaimInSameTransaction() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));
        when(userRepository.findById(2L)).thenReturn(Optional.of(agent));
        when(referenceGenerator.receiptReference(any(LocalDate.class))).thenReturn("RCPT-20261223-SET001");
        when(paymentRepository.existsByPaymentReference(anyString())).thenReturn(false);
        stubSave();

        PaymentResponse response = paymentService.record(new PaymentCreateRequest(
                PaymentType.CLAIM_SETTLEMENT, 1L, 7L, new BigDecimal("18000.00"), PaymentMethod.NET_BANKING, "Settlement", null));

        verify(claimService).markSettled(claim, agentAuth());
        assertEquals(PaymentType.CLAIM_SETTLEMENT, response.paymentType());
        assertEquals(7L, response.claimId());
        assertEquals("CLM-2026-TEST01", response.claimNumber());
        verify(auditService).record(eq(agentAuth()), eq("CLAIM_SETTLEMENT_RECORDED"), eq("PAYMENT"), eq(20L), anyString());
    }

    @Test
    void settlementRequiresApprovedClaim() {
        claim.setStatus(ClaimStatus.SUBMITTED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> paymentService.record(
                new PaymentCreateRequest(PaymentType.CLAIM_SETTLEMENT, 1L, 7L, new BigDecimal("18000.00"), PaymentMethod.NET_BANKING, null, null)));

        assertTrue(ex.getMessage().contains("must be APPROVED"));
        verify(claimService, never()).markSettled(any(), any());
    }

    @Test
    void settlementAmountMustEqualApprovedAmount() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> paymentService.record(
                new PaymentCreateRequest(PaymentType.CLAIM_SETTLEMENT, 1L, 7L, new BigDecimal("17000.00"), PaymentMethod.NET_BANKING, null, null)));

        assertTrue(ex.getMessage().contains("must equal the approved claim amount of 18000.00"));
    }

    @Test
    void settlementRequiresClaimFromTheSamePolicy() {
        Policy otherPolicy = new Policy();
        otherPolicy.setId(2L);
        otherPolicy.setPolicyNumber("POL-2026-OTHER");
        claim.setPolicy(otherPolicy);
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));
        when(claimRepository.findWithDetailsById(7L)).thenReturn(Optional.of(claim));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> paymentService.record(
                new PaymentCreateRequest(PaymentType.CLAIM_SETTLEMENT, 1L, 7L, new BigDecimal("18000.00"), PaymentMethod.NET_BANKING, null, null)));

        assertTrue(ex.getMessage().contains("does not belong to policy"));
    }

    @Test
    void settlementRequiresClaimId() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(agentAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> paymentService.record(
                new PaymentCreateRequest(PaymentType.CLAIM_SETTLEMENT, 1L, null, new BigDecimal("18000.00"), PaymentMethod.NET_BANKING, null, null)));

        assertTrue(ex.getMessage().contains("claimId is required"));
    }

    @Test
    void futurePaymentDateIsRejected() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyRepository.findWithDetailsById(1L)).thenReturn(Optional.of(policy));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> paymentService.record(
                new PaymentCreateRequest(PaymentType.PREMIUM, 1L, null, new BigDecimal("11534.50"), PaymentMethod.UPI, null, LocalDate.now().plusDays(1))));

        assertTrue(ex.getMessage().contains("cannot be in the future"));
    }

    @Test
    void customerCannotReadAnotherCustomersPayment() {
        Payment payment = new Payment();
        payment.setId(20L);
        payment.setPolicy(policy);
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthUser(99L, "other@example.com", Role.CUSTOMER));
        when(paymentRepository.findWithDetailsById(20L)).thenReturn(Optional.of(payment));

        assertThrows(ForbiddenException.class, () -> paymentService.get(20L));
    }
}
