package com.insurance.service;

import com.insurance.dto.request.NomineeRequest;
import com.insurance.dto.response.NomineeResponse;
import com.insurance.entity.AppUser;
import com.insurance.entity.InsurancePlan;
import com.insurance.entity.Nominee;
import com.insurance.entity.Policy;
import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.entity.Role;
import com.insurance.exception.BadRequestException;
import com.insurance.exception.ResourceNotFoundException;
import com.insurance.mapper.PolicyMapper;
import com.insurance.repository.NomineeRepository;
import com.insurance.security.AuthUser;
import com.insurance.security.CurrentUserProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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
class NomineeServiceTest {

    @Mock
    private PolicyService policyService;
    @Mock
    private NomineeRepository nomineeRepository;
    @Mock
    private AuditService auditService;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private NomineeService nomineeService;

    private Policy policy;

    @BeforeEach
    void setUp() {
        nomineeService = new NomineeService(policyService, nomineeRepository, new PolicyMapper(), auditService, currentUserProvider);
        AppUser customer = new AppUser("Rohan Customer", "customer@insurance.local", "hash", Role.CUSTOMER, null, LocalDate.of(1994, 3, 10));
        customer.setId(3L);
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
    }

    private static AuthUser customerAuth() {
        return new AuthUser(3L, "customer@insurance.local", Role.CUSTOMER);
    }

    private Nominee nominee(long id, String name, String share) {
        Nominee nominee = new Nominee();
        nominee.setId(id);
        nominee.setPolicy(policy);
        nominee.setName(name);
        nominee.setRelationship("Mother");
        nominee.setSharePercent(new BigDecimal(share));
        return nominee;
    }

    private static NomineeRequest request(String name, String share) {
        return new NomineeRequest(name, "Mother", LocalDate.of(1965, 2, 1), new BigDecimal(share));
    }

    @Test
    void addNomineeWhenSharesStayWithinHundredPercent() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyService.requireAccessiblePolicy(1L, customerAuth())).thenReturn(policy);
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(1L)).thenReturn(List.of(nominee(1L, "Meera Raut", "60.00")));
        when(nomineeRepository.save(any(Nominee.class))).thenAnswer(inv -> {
            Nominee n = inv.getArgument(0);
            n.setId(2L);
            return n;
        });

        NomineeResponse response = nomineeService.add(1L, request("Aarav Raut", "40.00"));

        assertEquals(2L, response.id());
        assertEquals(new BigDecimal("40.00"), response.sharePercent());
        assertEquals("Aarav Raut", response.name());
        verify(auditService).record(eq(customerAuth()), eq("NOMINEE_ADDED"), eq("NOMINEE"), eq(2L), anyString());
    }

    @Test
    void addNomineeRejectedWhenTotalWouldExceedHundredPercent() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyService.requireAccessiblePolicy(1L, customerAuth())).thenReturn(policy);
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(1L)).thenReturn(List.of(nominee(1L, "Meera Raut", "60.00")));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> nomineeService.add(1L, request("Aarav Raut", "50.00")));

        assertTrue(ex.getMessage().contains("cannot exceed 100%"));
        assertTrue(ex.getMessage().contains("remaining share is 40%"));
        verify(nomineeRepository, never()).save(any());
    }

    @Test
    void addNomineeRejectedWhenPolicyAlreadyHasFiveNominees() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyService.requireAccessiblePolicy(1L, customerAuth())).thenReturn(policy);
        List<Nominee> five = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            five.add(nominee(i, "Nominee " + i, "10.00"));
        }
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(1L)).thenReturn(five);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> nomineeService.add(1L, request("Sixth", "10.00")));

        assertTrue(ex.getMessage().contains("at most 5 nominees"));
    }

    @Test
    void updateNomineeWithinLimitKeepsTotalValid() {
        Nominee first = nominee(1L, "Meera Raut", "60.00");
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyService.requireAccessiblePolicy(1L, customerAuth())).thenReturn(policy);
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(1L)).thenReturn(List.of(first, nominee(2L, "Aarav Raut", "30.00")));
        when(nomineeRepository.findById(1L)).thenReturn(Optional.of(first));
        when(nomineeRepository.save(any(Nominee.class))).thenAnswer(inv -> inv.getArgument(0));

        NomineeResponse response = nomineeService.update(1L, 1L, new NomineeRequest("Meera Raut-Kale", "Spouse", LocalDate.of(1965, 2, 1), new BigDecimal("70.00")));

        assertEquals("Spouse", response.relationship());
        assertEquals("Meera Raut-Kale", response.name());
        assertEquals(new BigDecimal("70.00"), response.sharePercent());
    }

    @Test
    void updateNomineeRejectedWhenTotalWouldExceedHundredPercent() {
        Nominee first = nominee(1L, "Meera Raut", "60.00");
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyService.requireAccessiblePolicy(1L, customerAuth())).thenReturn(policy);
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(1L)).thenReturn(List.of(first, nominee(2L, "Aarav Raut", "40.00")));
        when(nomineeRepository.findById(1L)).thenReturn(Optional.of(first));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> nomineeService.update(1L, 1L, request("Meera Raut", "70.00")));

        assertTrue(ex.getMessage().contains("cannot exceed 100%"));
        assertTrue(ex.getMessage().contains("at most 60%"));
        verify(nomineeRepository, never()).save(any());
    }

    @Test
    void removeNomineeDeletesIt() {
        Nominee first = nominee(1L, "Meera Raut", "100.00");
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyService.requireAccessiblePolicy(1L, customerAuth())).thenReturn(policy);
        when(nomineeRepository.findByPolicyIdOrderByIdAsc(1L)).thenReturn(List.of(first));
        when(nomineeRepository.findById(1L)).thenReturn(Optional.of(first));

        nomineeService.remove(1L, 1L);

        verify(nomineeRepository).delete(first);
        verify(auditService).record(eq(customerAuth()), eq("NOMINEE_REMOVED"), eq("NOMINEE"), eq(1L), anyString());
    }

    @Test
    void nomineeChangesAreBlockedForCancelledPolicies() {
        policy.setStatus(PolicyStatus.CANCELLED);
        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyService.requireAccessiblePolicy(1L, customerAuth())).thenReturn(policy);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> nomineeService.add(1L, request("Meera Raut", "100.00")));

        assertTrue(ex.getMessage().contains("CANCELLED"));
    }

    @Test
    void nomineeOfAnotherPolicyIsNotFound() {
        Nominee other = nominee(5L, "Someone", "100.00");
        Policy otherPolicy = new Policy();
        otherPolicy.setId(2L);
        other.setPolicy(otherPolicy);

        when(currentUserProvider.requireCurrentUser()).thenReturn(customerAuth());
        when(policyService.requireAccessiblePolicy(1L, customerAuth())).thenReturn(policy);
        when(nomineeRepository.findById(5L)).thenReturn(Optional.of(other));

        assertThrows(ResourceNotFoundException.class,
                () -> nomineeService.update(1L, 5L, request("Someone", "100.00")));
    }
}
