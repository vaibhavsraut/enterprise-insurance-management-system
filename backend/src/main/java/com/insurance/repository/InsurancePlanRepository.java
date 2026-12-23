package com.insurance.repository;

import com.insurance.entity.InsurancePlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InsurancePlanRepository extends JpaRepository<InsurancePlan, Long> {

    Optional<InsurancePlan> findByPlanCode(String planCode);

    boolean existsByPlanCodeIgnoreCase(String planCode);

    List<InsurancePlan> findByActiveTrueOrderByCategoryAscNameAsc();

    List<InsurancePlan> findAllByOrderByCategoryAscNameAsc();
}
