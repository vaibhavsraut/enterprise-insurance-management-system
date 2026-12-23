package com.insurance.mapper;

import com.insurance.dto.response.NomineeResponse;
import com.insurance.dto.response.PolicyDetail;
import com.insurance.dto.response.PolicySummary;
import com.insurance.dto.response.PremiumBreakdown;
import com.insurance.entity.Nominee;
import com.insurance.entity.Policy;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PolicyMapper {

    public PolicySummary toSummary(Policy policy) {
        return new PolicySummary(
                policy.getId(),
                policy.getPolicyNumber(),
                policy.getCustomer().getId(),
                policy.getCustomer().getFullName(),
                policy.getPlan().getId(),
                policy.getPlan().getName(),
                policy.getPlan().getCategory(),
                policy.getStatus(),
                policy.getCoverageAmount(),
                policy.getTermYears(),
                policy.getRiskLevel(),
                policy.getAnnualPremium(),
                policy.getStartDate(),
                policy.getEndDate(),
                policy.getNextDueDate(),
                policy.getCreatedAt());
    }

    public PolicyDetail toDetail(Policy policy, List<Nominee> nominees) {
        java.math.BigDecimal totalShare = nominees.stream()
                .map(Nominee::getSharePercent)
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        boolean complete = nominees.isEmpty() || totalShare.compareTo(new java.math.BigDecimal("100")) == 0;
        return new PolicyDetail(
                policy.getId(),
                policy.getPolicyNumber(),
                policy.getCustomer().getId(),
                policy.getCustomer().getFullName(),
                policy.getCustomer().getEmail(),
                policy.getPlan().getId(),
                policy.getPlan().getName(),
                policy.getPlan().getCategory(),
                policy.getStatus(),
                policy.getAgeAtIssue(),
                policy.getCoverageAmount(),
                policy.getTermYears(),
                policy.getRiskLevel(),
                policy.getAnnualPremium(),
                policy.getStartDate(),
                policy.getEndDate(),
                policy.getNextDueDate(),
                policy.getCreatedAt(),
                breakdownOf(policy),
                nominees.stream().map(this::toNomineeResponse).toList(),
                totalShare,
                complete);
    }

    /** Rebuilds the premium breakdown from the snapshot stored on the policy. */
    public PremiumBreakdown breakdownOf(Policy policy) {
        return new PremiumBreakdown(
                policy.getPlan().getId(),
                policy.getPlan().getPlanCode(),
                policy.getPlan().getName(),
                policy.getPlan().getCategory(),
                policy.getAgeAtIssue(),
                ageBandLabel(policy.getAgeAtIssue()),
                policy.getCoverageAmount(),
                policy.getTermYears(),
                policy.getRiskLevel(),
                policy.getBasePremium(),
                policy.getAgeFactor(),
                policy.getCoverageFactor(),
                policy.getTermFactor(),
                policy.getRiskFactor(),
                policy.getGrossPremium(),
                policy.getTaxPercent(),
                policy.getTaxAmount(),
                policy.getAnnualPremium(),
                "INR");
    }

    public NomineeResponse toNomineeResponse(Nominee nominee) {
        return new NomineeResponse(
                nominee.getId(),
                nominee.getPolicy().getId(),
                nominee.getName(),
                nominee.getRelationship(),
                nominee.getDateOfBirth(),
                nominee.getSharePercent());
    }

    /** Human readable age band used by the premium calculator. */
    public static String ageBandLabel(int age) {
        if (age <= 30) {
            return "18-30";
        } else if (age <= 40) {
            return "31-40";
        } else if (age <= 50) {
            return "41-50";
        } else if (age <= 60) {
            return "51-60";
        } else if (age <= 70) {
            return "61-70";
        }
        return "71+";
    }
}
