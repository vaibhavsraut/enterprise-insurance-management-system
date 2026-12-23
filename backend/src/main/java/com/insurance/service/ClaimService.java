package com.insurance.service;

import com.insurance.dto.request.ClaimCreateRequest;
import com.insurance.dto.request.ClaimStatusUpdateRequest;
import com.insurance.dto.response.ClaimResponse;
import com.insurance.dto.response.PageResponse;
import com.insurance.entity.AppUser;
import com.insurance.entity.Claim;
import com.insurance.entity.ClaimStatus;
import com.insurance.entity.Policy;
import com.insurance.exception.BadRequestException;
import com.insurance.exception.ForbiddenException;
import com.insurance.exception.ResourceNotFoundException;
import com.insurance.mapper.ClaimMapper;
import com.insurance.repository.ClaimRepository;
import com.insurance.repository.NomineeRepository;
import com.insurance.repository.PolicyRepository;
import com.insurance.repository.UserRepository;
import com.insurance.repository.spec.ClaimSpecifications;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Claim workflow:
 * SUBMITTED -> UNDER_REVIEW -> APPROVED -> SETTLED (settlement is recorded by PaymentService)
 * SUBMITTED -> UNDER_REVIEW -> REJECTED (remarks required)
 */
@Service
@RequiredArgsConstructor
public class ClaimService {

    private static final Logger log = LoggerFactory.getLogger(ClaimService.class);

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "claimNumber", "claimNumber",
            "claimedAmount", "claimedAmount",
            "approvedAmount", "approvedAmount",
            "status", "status",
            "incidentDate", "incidentDate",
            "submittedAt", "submittedAt");

    private final ClaimRepository claimRepository;
    private final PolicyRepository policyRepository;
    private final UserRepository userRepository;
    private final NomineeRepository nomineeRepository;
    private final ClaimMapper claimMapper;
    private final ReferenceGenerator referenceGenerator;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;
    private final SortParser sortParser;

    /** A customer files a claim on their own ACTIVE policy. */
    @Transactional
    public ClaimResponse submit(ClaimCreateRequest request) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Policy policy = policyRepository.findWithDetailsById(request.policyId())
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found with id " + request.policyId()));
        if (!policy.getCustomer().getId().equals(actor.id())) {
            throw new ForbiddenException("Customers can submit claims only for their own policies");
        }

        LocalDate today = LocalDate.now();
        if (policy.getStatus() != com.insurance.entity.PolicyStatus.ACTIVE) {
            throw new BadRequestException("Claim cannot be submitted because policy " + policy.getPolicyNumber()
                    + " is " + policy.getStatus() + ". Only ACTIVE policies are eligible for claims");
        }
        if (!policy.isClaimEligible(today)) {
            throw new BadRequestException("Claim cannot be submitted because the cover period of policy "
                    + policy.getPolicyNumber() + " ended on " + policy.getEndDate());
        }
        if (request.incidentDate().isBefore(policy.getStartDate())) {
            throw new BadRequestException("Incident date cannot be before the policy start date " + policy.getStartDate());
        }
        if (request.claimedAmount().compareTo(policy.getCoverageAmount()) > 0) {
            throw new BadRequestException("Claimed amount cannot exceed the policy coverage amount of "
                    + policy.getCoverageAmount().toPlainString());
        }

        BigDecimal nomineeTotal = PolicyService.totalShare(nomineeRepository.findByPolicyIdOrderByIdAsc(policy.getId()));
        boolean hasNominees = nomineeRepository.countByPolicyId(policy.getId()) > 0;
        if (hasNominees && nomineeTotal.compareTo(new BigDecimal("100")) != 0) {
            throw new BadRequestException("Nominee shares must total exactly 100% before a claim can be submitted. Current total is "
                    + nomineeTotal.stripTrailingZeros().toPlainString() + "%");
        }

        AppUser customer = policy.getCustomer();
        Claim claim = new Claim();
        claim.setClaimNumber(nextClaimNumber(today.getYear()));
        claim.setPolicy(policy);
        claim.setCustomer(customer);
        claim.setClaimType(request.claimType());
        claim.setIncidentDate(request.incidentDate());
        claim.setDescription(request.description().trim());
        claim.setClaimedAmount(request.claimedAmount());
        claim.setStatus(ClaimStatus.SUBMITTED);
        Claim saved = claimRepository.save(claim);

        auditService.record(actor, "CLAIM_SUBMITTED", "CLAIM", saved.getId(),
                "Claim " + saved.getClaimNumber() + " submitted on policy " + policy.getPolicyNumber()
                        + " for amount " + saved.getClaimedAmount());
        log.info("Claim submitted claimNumber={} policy={} amount={}", saved.getClaimNumber(), policy.getPolicyNumber(), saved.getClaimedAmount());
        return claimMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> list(ClaimStatus status, Long policyId, int page, int size, String sort) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        if (page < 0) {
            throw new BadRequestException("Page index must be 0 or greater");
        }
        if (size < 1 || size > 100) {
            throw new BadRequestException("Page size must be between 1 and 100");
        }
        Long scopeCustomerId = actor.isStaff() ? null : actor.id();
        Sort sortBy = sortParser.parse(sort, SORT_FIELDS, "submittedAt,desc");
        Pageable pageable = PageRequest.of(page, size, sortBy);

        Page<Claim> result = claimRepository.findAll(
                ClaimSpecifications.filter(scopeCustomerId, policyId, status), pageable);
        return PageResponse.from(result, claimMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public ClaimResponse get(Long id) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Claim claim = requireAccessibleClaim(id, actor);
        return claimMapper.toResponse(claim);
    }

    /** Agent or admin moves a claim through the review workflow. */
    @Transactional
    public ClaimResponse updateStatus(Long id, ClaimStatusUpdateRequest request) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Claim claim = claimRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found with id " + id));
        ClaimStatus current = claim.getStatus();
        ClaimStatus target = request.status();
        AppUser reviewer = userRepository.findById(actor.id())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id " + actor.id()));
        LocalDateTime now = LocalDateTime.now();

        if (current == target) {
            throw new BadRequestException("Claim " + claim.getClaimNumber() + " is already " + current);
        }

        switch (target) {
            case UNDER_REVIEW -> {
                if (current != ClaimStatus.SUBMITTED) {
                    throw new BadRequestException("Cannot change claim status from " + current + " to " + target);
                }
                claim.setStatus(ClaimStatus.UNDER_REVIEW);
                claim.setReviewer(reviewer);
                claim.setReviewedAt(now);
                if (request.remarks() != null && !request.remarks().isBlank()) {
                    claim.setReviewRemarks(request.remarks().trim());
                }
                auditService.record(actor, "CLAIM_UNDER_REVIEW", "CLAIM", claim.getId(),
                        "Claim " + claim.getClaimNumber() + " moved to UNDER_REVIEW");
            }
            case APPROVED -> {
                if (current != ClaimStatus.UNDER_REVIEW) {
                    throw new BadRequestException("Cannot change claim status from " + current + " to " + target
                            + ". A claim must be UNDER_REVIEW before it can be approved");
                }
                if (request.approvedAmount() == null) {
                    throw new BadRequestException("Approved amount is required when approving a claim");
                }
                if (request.approvedAmount().compareTo(claim.getClaimedAmount()) > 0) {
                    throw new BadRequestException("Approved amount cannot exceed the claimed amount of "
                            + claim.getClaimedAmount().toPlainString());
                }
                if (request.approvedAmount().compareTo(claim.getPolicy().getCoverageAmount()) > 0) {
                    throw new BadRequestException("Approved amount cannot exceed the policy coverage amount of "
                            + claim.getPolicy().getCoverageAmount().toPlainString());
                }
                claim.setStatus(ClaimStatus.APPROVED);
                claim.setApprovedAmount(request.approvedAmount());
                claim.setReviewer(reviewer);
                claim.setReviewedAt(now);
                if (request.remarks() != null && !request.remarks().isBlank()) {
                    claim.setReviewRemarks(request.remarks().trim());
                }
                auditService.record(actor, "CLAIM_APPROVED", "CLAIM", claim.getId(),
                        "Claim " + claim.getClaimNumber() + " approved for amount " + claim.getApprovedAmount());
            }
            case REJECTED -> {
                if (current != ClaimStatus.UNDER_REVIEW) {
                    throw new BadRequestException("Cannot change claim status from " + current + " to " + target
                            + ". A claim must be UNDER_REVIEW before it can be rejected");
                }
                if (request.remarks() == null || request.remarks().isBlank()) {
                    throw new BadRequestException("Remarks are required when rejecting a claim");
                }
                claim.setStatus(ClaimStatus.REJECTED);
                claim.setReviewer(reviewer);
                claim.setReviewedAt(now);
                claim.setReviewRemarks(request.remarks().trim());
                auditService.record(actor, "CLAIM_REJECTED", "CLAIM", claim.getId(),
                        "Claim " + claim.getClaimNumber() + " rejected. Remarks: " + claim.getReviewRemarks());
            }
            case SETTLED -> throw new BadRequestException(
                    "A claim becomes SETTLED when a CLAIM_SETTLEMENT payment is recorded through POST /api/payments");
            case SUBMITTED -> throw new BadRequestException("Cannot change claim status from " + current + " to SUBMITTED");
        }

        Claim saved = claimRepository.save(claim);
        log.info("Claim {} status {} -> {} by {}", saved.getClaimNumber(), current, target, actor.email());
        return claimMapper.toResponse(saved);
    }

    /** Marks an APPROVED claim as SETTLED. Called by PaymentService inside its transaction. */
    @Transactional
    void markSettled(Claim claim, AuthUser actor) {
        claim.setStatus(ClaimStatus.SETTLED);
        claim.setSettledAt(LocalDateTime.now());
        claimRepository.save(claim);
        auditService.record(actor, "CLAIM_SETTLED", "CLAIM", claim.getId(),
                "Claim " + claim.getClaimNumber() + " settled for amount " + claim.getApprovedAmount());
        log.info("Claim {} settled by {}", claim.getClaimNumber(), actor.email());
    }

    private Claim requireAccessibleClaim(Long id, AuthUser actor) {
        Claim claim = claimRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found with id " + id));
        if (!actor.isStaff() && !claim.getCustomer().getId().equals(actor.id())) {
            throw new ForbiddenException("You can only access your own claims");
        }
        return claim;
    }

    private String nextClaimNumber(int year) {
        String number;
        do {
            number = referenceGenerator.claimNumber(year);
        } while (claimRepository.existsByClaimNumber(number));
        return number;
    }

    /** Claim history of one policy. Customers can only read their own policies' claims. */
    @Transactional(readOnly = true)
    public List<ClaimResponse> listByPolicy(Long policyId) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Policy policy = policyRepository.findWithDetailsById(policyId)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found with id " + policyId));
        if (!actor.isStaff() && !policy.getCustomer().getId().equals(actor.id())) {
            throw new ForbiddenException("You can only access claims of your own policies");
        }
        return claimRepository.findByPolicyIdOrderBySubmittedAtDescIdDesc(policyId).stream()
                .map(claimMapper::toResponse).toList();
    }
}
