package com.insurance.mapper;

import com.insurance.dto.response.ClaimResponse;
import com.insurance.entity.Claim;
import org.springframework.stereotype.Component;

@Component
public class ClaimMapper {

    public ClaimResponse toResponse(Claim claim) {
        return new ClaimResponse(
                claim.getId(),
                claim.getClaimNumber(),
                claim.getPolicy().getId(),
                claim.getPolicy().getPolicyNumber(),
                claim.getPolicy().getPlan().getName(),
                claim.getPolicy().getPlan().getCategory(),
                claim.getCustomer().getId(),
                claim.getCustomer().getFullName(),
                claim.getClaimType(),
                claim.getIncidentDate(),
                claim.getDescription(),
                claim.getClaimedAmount(),
                claim.getApprovedAmount(),
                claim.getStatus(),
                claim.getReviewer() != null ? claim.getReviewer().getId() : null,
                claim.getReviewer() != null ? claim.getReviewer().getFullName() : null,
                claim.getReviewRemarks(),
                claim.getSubmittedAt(),
                claim.getReviewedAt(),
                claim.getSettledAt());
    }
}
