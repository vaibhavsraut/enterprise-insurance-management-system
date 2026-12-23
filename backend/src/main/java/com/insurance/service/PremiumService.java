package com.insurance.service;

import com.insurance.dto.request.PremiumQuoteRequest;
import com.insurance.dto.response.PremiumBreakdown;
import com.insurance.entity.InsurancePlan;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quotes a premium for any authenticated user without issuing a policy. */
@Service
@RequiredArgsConstructor
public class PremiumService {

    private final PlanService planService;
    private final PremiumCalculator premiumCalculator;

    @Transactional(readOnly = true)
    public PremiumBreakdown quote(PremiumQuoteRequest request) {
        InsurancePlan plan = planService.requirePlan(request.planId());
        return premiumCalculator.calculate(plan, request.age(), request.coverageAmount(),
                request.termYears(), request.riskLevel());
    }
}
