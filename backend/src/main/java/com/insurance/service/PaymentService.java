package com.insurance.service;

import com.insurance.dto.request.PaymentCreateRequest;
import com.insurance.dto.response.PageResponse;
import com.insurance.dto.response.PaymentResponse;
import com.insurance.entity.AppUser;
import com.insurance.entity.Claim;
import com.insurance.entity.ClaimStatus;
import com.insurance.entity.Payment;
import com.insurance.entity.PaymentStatus;
import com.insurance.entity.PaymentType;
import com.insurance.entity.Policy;
import com.insurance.entity.PolicyStatus;
import com.insurance.exception.BadRequestException;
import com.insurance.exception.ForbiddenException;
import com.insurance.exception.ResourceNotFoundException;
import com.insurance.mapper.PaymentMapper;
import com.insurance.repository.ClaimRepository;
import com.insurance.repository.PaymentRepository;
import com.insurance.repository.PolicyRepository;
import com.insurance.repository.UserRepository;
import com.insurance.repository.spec.PaymentSpecifications;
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

import java.time.LocalDate;
import java.util.Map;

/**
 * Records premium payments and claim settlements. No payment gateway is used:
 * a payment is a ledger entry with a receipt reference.
 *
 * Premium payment rules:
 *  - only for ACTIVE or LAPSED policies
 *  - amount must equal the policy's annual premium
 *  - paying a LAPSED policy brings it back to ACTIVE
 *  - nextDueDate moves to paymentDate + 1 year, capped at the policy end date
 *
 * Claim settlement rules:
 *  - staff only, claim must be APPROVED and belong to the policy
 *  - amount must equal the approved amount
 *  - the claim becomes SETTLED in the same transaction
 */
@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "paymentDate", "paymentDate",
            "amount", "amount",
            "createdAt", "createdAt",
            "paymentReference", "paymentReference");

    private final PaymentRepository paymentRepository;
    private final PolicyRepository policyRepository;
    private final ClaimRepository claimRepository;
    private final UserRepository userRepository;
    private final ClaimService claimService;
    private final PaymentMapper paymentMapper;
    private final ReferenceGenerator referenceGenerator;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;
    private final SortParser sortParser;

    @Transactional
    public PaymentResponse record(PaymentCreateRequest request) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Policy policy = policyRepository.findWithDetailsById(request.policyId())
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found with id " + request.policyId()));

        boolean staff = actor.isStaff();
        if (!staff && !policy.getCustomer().getId().equals(actor.id())) {
            throw new ForbiddenException("Customers can record payments only for their own policies");
        }

        LocalDate today = LocalDate.now();
        LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : today;
        if (paymentDate.isAfter(today)) {
            throw new BadRequestException("Payment date cannot be in the future");
        }

        Claim claim = null;
        if (request.paymentType() == PaymentType.PREMIUM) {
            recordPremiumRules(policy, request);
            advanceRenewal(policy, paymentDate);
        } else {
            if (!staff) {
                throw new ForbiddenException("Only agents or admins can record claim settlements");
            }
            claim = settleClaimRules(policy, request);
            claimService.markSettled(claim, actor);
        }

        AppUser recordedBy = userRepository.findById(actor.id())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id " + actor.id()));

        Payment payment = new Payment();
        payment.setPaymentReference(nextReference(paymentDate));
        payment.setPolicy(policy);
        payment.setClaim(claim);
        payment.setPaymentType(request.paymentType());
        payment.setAmount(request.amount());
        payment.setMethod(request.method());
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());
        payment.setPaymentDate(paymentDate);
        payment.setRecordedBy(recordedBy);
        Payment saved = paymentRepository.save(payment);

        String action = request.paymentType() == PaymentType.PREMIUM ? "PREMIUM_PAYMENT_RECORDED" : "CLAIM_SETTLEMENT_RECORDED";
        auditService.record(actor, action, "PAYMENT", saved.getId(),
                "Receipt " + saved.getPaymentReference() + " for " + saved.getAmount() + " on policy " + policy.getPolicyNumber());
        log.info("Payment recorded reference={} type={} policy={} amount={}",
                saved.getPaymentReference(), saved.getPaymentType(), policy.getPolicyNumber(), saved.getAmount());
        return paymentMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> list(PaymentType paymentType, Long policyId, int page, int size, String sort) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        if (page < 0) {
            throw new BadRequestException("Page index must be 0 or greater");
        }
        if (size < 1 || size > 100) {
            throw new BadRequestException("Page size must be between 1 and 100");
        }
        Long scopeCustomerId = actor.isStaff() ? null : actor.id();
        Sort sortBy = sortParser.parse(sort, SORT_FIELDS, "paymentDate,desc");
        Pageable pageable = PageRequest.of(page, size, sortBy);

        Page<Payment> result = paymentRepository.findAll(
                PaymentSpecifications.filter(scopeCustomerId, policyId, paymentType), pageable);
        return PageResponse.from(result, paymentMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(Long id) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        Payment payment = paymentRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id " + id));
        if (!actor.isStaff() && !payment.getPolicy().getCustomer().getId().equals(actor.id())) {
            throw new ForbiddenException("You can only access your own payments");
        }
        return paymentMapper.toResponse(payment);
    }

    private void recordPremiumRules(Policy policy, PaymentCreateRequest request) {
        if (request.claimId() != null) {
            throw new BadRequestException("claimId is only allowed for CLAIM_SETTLEMENT payments");
        }
        if (policy.getStatus() != PolicyStatus.ACTIVE && policy.getStatus() != PolicyStatus.LAPSED) {
            throw new BadRequestException("Premium payments can be recorded only for ACTIVE or LAPSED policies. Policy "
                    + policy.getPolicyNumber() + " is " + policy.getStatus());
        }
        if (request.amount().compareTo(policy.getAnnualPremium()) != 0) {
            throw new BadRequestException("Premium payment amount must equal the policy annual premium of "
                    + policy.getAnnualPremium().toPlainString());
        }
    }

    private void advanceRenewal(Policy policy, LocalDate paymentDate) {
        if (policy.getStatus() == PolicyStatus.LAPSED) {
            policy.setStatus(PolicyStatus.ACTIVE);
        }
        LocalDate nextDue = paymentDate.plusYears(1);
        if (nextDue.isAfter(policy.getEndDate())) {
            nextDue = policy.getEndDate();
        }
        policy.setNextDueDate(nextDue);
        policyRepository.save(policy);
    }

    private Claim settleClaimRules(Policy policy, PaymentCreateRequest request) {
        if (request.claimId() == null) {
            throw new BadRequestException("claimId is required for CLAIM_SETTLEMENT payments");
        }
        Claim claim = claimRepository.findWithDetailsById(request.claimId())
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found with id " + request.claimId()));
        if (!claim.getPolicy().getId().equals(policy.getId())) {
            throw new BadRequestException("Claim " + claim.getClaimNumber() + " does not belong to policy " + policy.getPolicyNumber());
        }
        if (claim.getStatus() != ClaimStatus.APPROVED) {
            throw new BadRequestException("Claim " + claim.getClaimNumber() + " must be APPROVED before settlement. Current status is "
                    + claim.getStatus());
        }
        if (request.amount().compareTo(claim.getApprovedAmount()) != 0) {
            throw new BadRequestException("Settlement amount must equal the approved claim amount of "
                    + claim.getApprovedAmount().toPlainString());
        }
        return claim;
    }

    private String nextReference(LocalDate paymentDate) {
        String reference;
        do {
            reference = referenceGenerator.receiptReference(paymentDate);
        } while (paymentRepository.existsByPaymentReference(reference));
        return reference;
    }
}
