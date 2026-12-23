package com.insurance.service;

import com.insurance.dto.request.NomineeRequest;
import com.insurance.dto.response.NomineeResponse;
import com.insurance.entity.Nominee;
import com.insurance.entity.Policy;
import com.insurance.entity.PolicyStatus;
import com.insurance.exception.BadRequestException;
import com.insurance.exception.ResourceNotFoundException;
import com.insurance.mapper.PolicyMapper;
import com.insurance.repository.NomineeRepository;
import com.insurance.security.AuthUser;
import com.insurance.security.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Nominee rules:
 *  - at most 5 nominees per policy
 *  - shares are positive and the total of all nominees may never exceed 100%
 *  - a policy with nominees can file a claim only when shares total exactly 100%
 *    (checked by ClaimService); the policy detail exposes nomineeTotalShare and
 *    nomineesComplete so the UI can show the remaining share
 *  - nominees of CANCELLED or EXPIRED policies cannot be changed
 */
@Service
@RequiredArgsConstructor
public class NomineeService {

    public static final int MAX_NOMINEES = 5;

    private final PolicyService policyService;
    private final NomineeRepository nomineeRepository;
    private final PolicyMapper policyMapper;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;

    @Transactional(readOnly = true)
    public List<NomineeResponse> list(Long policyId) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        policyService.requireAccessiblePolicy(policyId, actor);
        return nomineeRepository.findByPolicyIdOrderByIdAsc(policyId).stream()
                .map(policyMapper::toNomineeResponse).toList();
    }

    @Transactional
    public NomineeResponse add(Long policyId, NomineeRequest request) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Policy policy = policyService.requireAccessiblePolicy(policyId, actor);
        ensureModifiable(policy);

        List<Nominee> existing = nomineeRepository.findByPolicyIdOrderByIdAsc(policyId);
        if (existing.size() >= MAX_NOMINEES) {
            throw new BadRequestException("A policy can have at most " + MAX_NOMINEES + " nominees");
        }
        BigDecimal currentTotal = PolicyService.totalShare(existing);
        BigDecimal newTotal = currentTotal.add(request.sharePercent());
        if (newTotal.compareTo(new BigDecimal("100")) > 0) {
            throw new BadRequestException("Nominee shares cannot exceed 100% in total. Current total is "
                    + currentTotal.stripTrailingZeros().toPlainString() + "% so the remaining share is "
                    + new BigDecimal("100").subtract(currentTotal).stripTrailingZeros().toPlainString() + "%");
        }

        Nominee nominee = new Nominee();
        nominee.setPolicy(policy);
        nominee.setName(request.name().trim());
        nominee.setRelationship(request.relationship().trim());
        nominee.setDateOfBirth(request.dateOfBirth());
        nominee.setSharePercent(request.sharePercent());
        Nominee saved = nomineeRepository.save(nominee);

        auditService.record(actor, "NOMINEE_ADDED", "NOMINEE", saved.getId(),
                "Added nominee " + saved.getName() + " (" + saved.getSharePercent() + "%) to policy " + policy.getPolicyNumber());
        return policyMapper.toNomineeResponse(saved);
    }

    @Transactional
    public NomineeResponse update(Long policyId, Long nomineeId, NomineeRequest request) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Policy policy = policyService.requireAccessiblePolicy(policyId, actor);
        ensureModifiable(policy);

        Nominee nominee = requireNominee(policyId, nomineeId);
        BigDecimal otherTotal = nomineeRepository.findByPolicyIdOrderByIdAsc(policyId).stream()
                .filter(n -> !n.getId().equals(nomineeId))
                .map(Nominee::getSharePercent)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal newTotal = otherTotal.add(request.sharePercent());
        if (newTotal.compareTo(new BigDecimal("100")) > 0) {
            throw new BadRequestException("Nominee shares cannot exceed 100% in total. Other nominees hold "
                    + otherTotal.stripTrailingZeros().toPlainString() + "% so this nominee can hold at most "
                    + new BigDecimal("100").subtract(otherTotal).stripTrailingZeros().toPlainString() + "%");
        }

        nominee.setName(request.name().trim());
        nominee.setRelationship(request.relationship().trim());
        nominee.setDateOfBirth(request.dateOfBirth());
        nominee.setSharePercent(request.sharePercent());
        Nominee saved = nomineeRepository.save(nominee);

        auditService.record(actor, "NOMINEE_UPDATED", "NOMINEE", saved.getId(),
                "Updated nominee " + saved.getName() + " (" + saved.getSharePercent() + "%) on policy " + policy.getPolicyNumber());
        return policyMapper.toNomineeResponse(saved);
    }

    @Transactional
    public void remove(Long policyId, Long nomineeId) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Policy policy = policyService.requireAccessiblePolicy(policyId, actor);
        ensureModifiable(policy);

        Nominee nominee = requireNominee(policyId, nomineeId);
        BigDecimal remainingTotal = nomineeRepository.findByPolicyIdOrderByIdAsc(policyId).stream()
                .filter(n -> !n.getId().equals(nomineeId))
                .map(Nominee::getSharePercent)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        nomineeRepository.delete(nominee);
        auditService.record(actor, "NOMINEE_REMOVED", "NOMINEE", nomineeId,
                "Removed nominee " + nominee.getName() + " from policy " + policy.getPolicyNumber()
                        + ". Remaining nominee share: " + remainingTotal.stripTrailingZeros().toPlainString() + "%");
    }

    @Transactional(readOnly = true)
    public BigDecimal totalShare(Long policyId) {
        return PolicyService.totalShare(nomineeRepository.findByPolicyIdOrderByIdAsc(policyId));
    }

    private Nominee requireNominee(Long policyId, Long nomineeId) {
        return nomineeRepository.findById(nomineeId)
                .filter(n -> n.getPolicy().getId().equals(policyId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Nominee not found with id " + nomineeId + " on policy " + policyId));
    }

    private static void ensureModifiable(Policy policy) {
        if (policy.getStatus() == PolicyStatus.CANCELLED || policy.getStatus() == PolicyStatus.EXPIRED) {
            throw new BadRequestException("Nominees cannot be changed for a " + policy.getStatus() + " policy");
        }
    }
}
