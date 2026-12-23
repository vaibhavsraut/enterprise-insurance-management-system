package com.insurance.mapper;

import com.insurance.dto.response.PlanResponse;
import com.insurance.entity.InsurancePlan;
import org.springframework.stereotype.Component;

@Component
public class PlanMapper {

    public PlanResponse toResponse(InsurancePlan plan) {
        return new PlanResponse(
                plan.getId(),
                plan.getPlanCode(),
                plan.getName(),
                plan.getCategory(),
                plan.getDescription(),
                plan.getBasePremium(),
                plan.getMinCoverage(),
                plan.getMaxCoverage(),
                plan.getMinAge(),
                plan.getMaxAge(),
                plan.getMinTermYears(),
                plan.getMaxTermYears(),
                plan.isActive(),
                plan.getCreatedAt());
    }
}
