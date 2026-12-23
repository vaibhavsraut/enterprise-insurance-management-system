package com.insurance.service;

import com.insurance.dto.request.PlanRequest;
import com.insurance.dto.response.PlanResponse;
import com.insurance.entity.InsurancePlan;
import com.insurance.exception.BadRequestException;
import com.insurance.exception.ConflictException;
import com.insurance.exception.ResourceNotFoundException;
import com.insurance.mapper.PlanMapper;
import com.insurance.repository.InsurancePlanRepository;
import com.insurance.security.AuthUser;
import com.insurance.security.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class PlanService {

    private final InsurancePlanRepository planRepository;
    private final PlanMapper planMapper;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;

    @Transactional(readOnly = true)
    public List<PlanResponse> list(boolean includeInactive) {
        List<InsurancePlan> plans;
        if (includeInactive && currentUserProvider.requireCurrentUser().isAdmin()) {
            plans = planRepository.findAllByOrderByCategoryAscNameAsc();
        } else {
            plans = planRepository.findByActiveTrueOrderByCategoryAscNameAsc();
        }
        return plans.stream().map(planMapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public PlanResponse get(Long id) {
        return planMapper.toResponse(requirePlan(id));
    }

    @Transactional(readOnly = true)
    public InsurancePlan requirePlan(Long id) {
        return planRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Insurance plan not found with id " + id));
    }

    @Transactional
    public PlanResponse create(PlanRequest request) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        String code = normalizeCode(request.planCode());
        if (planRepository.existsByPlanCodeIgnoreCase(code)) {
            throw new ConflictException("An insurance plan with code " + code + " already exists");
        }
        validateRanges(request);

        InsurancePlan plan = new InsurancePlan();
        apply(plan, request, code);
        plan.setActive(true);
        plan = planRepository.save(plan);
        auditService.record(actor, "PLAN_CREATED", "INSURANCE_PLAN", plan.getId(), "Created plan " + code + " (" + plan.getName() + ")");
        return planMapper.toResponse(plan);
    }

    @Transactional
    public PlanResponse update(Long id, PlanRequest request) {
        AuthUser actor = currentUserProvider.requireCurrentUser();
        InsurancePlan plan = requirePlan(id);
        String code = normalizeCode(request.planCode());
        planRepository.findByPlanCode(code)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ConflictException("An insurance plan with code " + code + " already exists");
                });
        validateRanges(request);

        apply(plan, request, code);
        plan = planRepository.save(plan);
        auditService.record(actor, "PLAN_UPDATED", "INSURANCE_PLAN", plan.getId(), "Updated plan " + code);
        return planMapper.toResponse(plan);
    }

    private void apply(InsurancePlan plan, PlanRequest request, String code) {
        plan.setPlanCode(code);
        plan.setName(request.name().trim());
        plan.setCategory(request.category());
        plan.setDescription(request.description());
        plan.setBasePremium(request.basePremium());
        plan.setMinCoverage(request.minCoverage());
        plan.setMaxCoverage(request.maxCoverage());
        plan.setMinAge(request.minAge());
        plan.setMaxAge(request.maxAge());
        plan.setMinTermYears(request.minTermYears());
        plan.setMaxTermYears(request.maxTermYears());
    }

    private void validateRanges(PlanRequest request) {
        if (request.maxCoverage().compareTo(request.minCoverage()) <= 0) {
            throw new BadRequestException("Maximum coverage must be greater than minimum coverage");
        }
        if (request.maxAge() <= request.minAge()) {
            throw new BadRequestException("Maximum age must be greater than minimum age");
        }
        if (request.maxTermYears() < request.minTermYears()) {
            throw new BadRequestException("Maximum term must be greater than or equal to minimum term");
        }
    }

    private static String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }
}
