package com.insurance.service;

import com.insurance.dto.request.PolicyCreateRequest;
import com.insurance.dto.response.PageResponse;
import com.insurance.dto.response.PolicyDetail;
import com.insurance.dto.response.PolicySummary;
import com.insurance.dto.response.PremiumBreakdown;
import com.insurance.entity.AppUser;
import com.insurance.entity.InsurancePlan;
import com.insurance.entity.Nominee;
import com.insurance.entity.Policy;
import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.entity.Role;
import com.insurance.exception.BadRequestException;
import com.insurance.exception.ForbiddenException;
import com.insurance.exception.ResourceNotFoundException;
import com.insurance.mapper.PolicyMapper;
import com.insurance.repository.InsurancePlanRepository;
import com.insurance.repository.NomineeRepository;
import com.insurance.repository.PolicyRepository;
import com.insurance.repository.UserRepository;
import com.insurance.repository.spec.PolicySpecifications;
import com.insurance.security.AuthUser;
import com.insurance.security.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PolicyService {

    private static final Logger log = LoggerFactory.getLogger(PolicyService.class);

    private static final Map<String, String> SORT_FIELDS = Map.ofEntries(
            Map.entry("policyNumber", "policyNumber"),
            Map.entry("annualPremium", "annualPremium"),
            Map.entry("coverageAmount", "coverageAmount"),
            Map.entry("startDate", "startDate"),
            Map.entry("endDate", "endDate"),
            Map.entry("nextDueDate", "nextDueDate"),
            Map.entry("status", "status"),
            Map.entry("createdAt", "createdAt"),
            Map.entry("customerName", "customer.fullName"),
            Map.entry("planName", "plan.name"),
            Map.entry("category", "plan.category"));

    private final PolicyRepository policyRepository;
    private final UserRepository userRepository;
    private final InsurancePlanRepository planRepository;
    private final NomineeRepository nomineeRepository;
    private final PremiumCalculator premiumCalculator;
    private final ReferenceGenerator referenceGenerator;
    private final PolicyMapper policyMapper;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;
    private final SortParser sortParser;

    /** Issues a policy after calculating its premium with the rule engine. */
    @Transactional
    public PolicyDetail issue(PolicyCreateRequest request) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        AppUser customer = resolveCustomer(actor, request.customerId());

        InsurancePlan plan = planRepository.findById(request.planId())
                .orElseThrow(() -> new ResourceNotFoundException("Insurance plan not found with id " + request.planId()));

        LocalDate today = LocalDate.now();
        LocalDate startDate = request.startDate() != null ? request.startDate() : today;
        if (startDate.isBefore(today)) {
            throw new BadRequestException("Policy start date cannot be in the past");
        }
        if (customer.getDateOfBirth() == null) {
            throw new BadRequestException("The customer must have a date of birth on record to issue a policy");
        }

        int age = PremiumCalculator.ageOn(customer.getDateOfBirth(), startDate);
        PremiumBreakdown quote = premiumCalculator.calculate(plan, age, request.coverageAmount(),
                request.termYears(), request.riskLevel());

        Policy policy = new Policy();
        policy.setPolicyNumber(nextPolicyNumber(startDate.getYear()));
        policy.setCustomer(customer);
        policy.setPlan(plan);
        policy.setStatus(PolicyStatus.ACTIVE);
        policy.setCoverageAmount(quote.coverageAmount());
        policy.setTermYears(quote.termYears());
        policy.setRiskLevel(quote.riskLevel());
        policy.setAgeAtIssue(age);
        policy.setBasePremium(quote.basePremium());
        policy.setAgeFactor(quote.ageFactor());
        policy.setCoverageFactor(quote.coverageFactor());
        policy.setTermFactor(quote.termFactor());
        policy.setRiskFactor(quote.riskFactor());
        policy.setGrossPremium(quote.grossPremium());
        policy.setTaxPercent(quote.taxPercent());
        policy.setTaxAmount(quote.taxAmount());
        policy.setAnnualPremium(quote.totalPremium());
        policy.setStartDate(startDate);
        policy.setEndDate(startDate.plusYears(quote.termYears()).minusDays(1));
        policy.setNextDueDate(firstDueDate(startDate, policy.getEndDate()));

        Policy saved = policyRepository.save(policy);
        auditService.record(actor, "POLICY_ISSUED", "POLICY", saved.getId(),
                "Issued " + saved.getPolicyNumber() + " for " + customer.getEmail() + " on plan "
                        + plan.getPlanCode() + " with annual premium " + saved.getAnnualPremium());
        log.info("Policy issued policyNumber={} customerId={} plan={} annualPremium={}",
                saved.getPolicyNumber(), customer.getId(), plan.getPlanCode(), saved.getAnnualPremium());
        return policyMapper.toDetail(saved, List.of());
    }

    @Transactional(readOnly = true)
    public PageResponse<PolicySummary> list(PolicyStatus status, PolicyCategory category, String search,
                                             Long customerId, int page, int size, String sort) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        validatePaging(page, size);

        // Customers are always scoped to their own policies, whatever they send in customerId.
        Long scopeCustomerId = actor.isStaff() ? customerId : actor.id();
        int safeSize = Math.min(size, 100);
        Sort sortBy = sortParser.parse(sort, SORT_FIELDS, "createdAt,desc");
        Pageable pageable = PageRequest.of(page, safeSize, sortBy);

        Page<Policy> result = policyRepository.findAll(
                PolicySpecifications.filter(scopeCustomerId, status, category, search), pageable);
        return PageResponse.from(result, policyMapper::toSummary);
    }

    @Transactional(readOnly = true)
    public PolicyDetail get(Long id) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Policy policy = requireAccessiblePolicy(id, actor);
        return toDetail(policy);
    }

    /** Changes the policy status after checking the allowed lifecycle transitions. */
    @Transactional
    public PolicyDetail updateStatus(Long id, PolicyStatus target) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Policy policy = policyRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found with id " + id));
        PolicyStatus current = policy.getStatus();
        if (current == target) {
            throw new BadRequestException("Policy " + policy.getPolicyNumber() + " is already " + current);
        }
        if (!current.canTransitionTo(target)) {
            throw new BadRequestException("Cannot change policy status from " + current + " to " + target);
        }
        policy.setStatus(target);
        Policy saved = policyRepository.save(policy);
        auditService.record(actor, "POLICY_STATUS_CHANGED", "POLICY", saved.getId(),
                "Policy " + saved.getPolicyNumber() + " status " + current + " -> " + target);
        log.info("Policy {} status changed {} -> {} by {}", saved.getPolicyNumber(), current, target, actor.email());
        return toDetail(saved);
    }

    /**
     * Loads a policy and checks that the caller may see it: staff can see all
     * policies, customers only their own.
     */
    @Transactional(readOnly = true)
    public Policy requireAccessiblePolicy(Long id, AuthUser actor) {
        Policy policy = policyRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found with id " + id));
        if (!actor.isStaff() && !policy.getCustomer().getId().equals(actor.id())) {
            throw new ForbiddenException("You can only access your own policies");
        }
        return policy;
    }

    public PolicyDetail toDetail(Policy policy) {
        List<Nominee> nominees = nomineeRepository.findByPolicyIdOrderByIdAsc(policy.getId());
        return policyMapper.toDetail(policy, nominees);
    }

    public static BigDecimal totalShare(List<Nominee> nominees) {
        return nominees.stream()
                .map(Nominee::getSharePercent)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private AppUser resolveCustomer(AuthUser actor, Long requestedCustomerId) {
        if (actor.isStaff()) {
            if (requestedCustomerId == null) {
                throw new BadRequestException("customerId is required when an agent or admin issues a policy");
            }
            return userRepository.findById(requestedCustomerId)
                    .filter(user -> user.getRole() == Role.CUSTOMER)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id " + requestedCustomerId));
        }
        if (requestedCustomerId != null && !requestedCustomerId.equals(actor.id())) {
            throw new ForbiddenException("Customers can buy policies only for themselves");
        }
        return userRepository.findById(actor.id())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id " + actor.id()));
    }

    private String nextPolicyNumber(int year) {
        String number;
        do {
            number = referenceGenerator.policyNumber(year);
        } while (policyRepository.existsByPolicyNumber(number));
        return number;
    }

    private static LocalDate firstDueDate(LocalDate startDate, LocalDate endDate) {
        LocalDate next = startDate.plusYears(1);
        return next.isAfter(endDate) ? endDate : next;
    }

    private static void validatePaging(int page, int size) {
        if (page < 0) {
            throw new BadRequestException("Page index must be 0 or greater");
        }
        if (size < 1 || size > 100) {
            throw new BadRequestException("Page size must be between 1 and 100");
        }
    }
}
