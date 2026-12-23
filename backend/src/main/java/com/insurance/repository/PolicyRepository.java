package com.insurance.repository;

import com.insurance.entity.Policy;
import com.insurance.entity.PolicyStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PolicyRepository extends JpaRepository<Policy, Long>, JpaSpecificationExecutor<Policy> {

    boolean existsByPolicyNumber(String policyNumber);

    long countByStatus(PolicyStatus status);

    @EntityGraph(attributePaths = {"plan", "customer"})
    Optional<Policy> findWithDetailsById(Long id);

    @Override
    @EntityGraph(attributePaths = {"plan", "customer"})
    org.springframework.data.domain.Page<Policy> findAll(org.springframework.data.jpa.domain.Specification<Policy> spec,
                                                         org.springframework.data.domain.Pageable pageable);

    @EntityGraph(attributePaths = {"plan", "customer"})
    List<Policy> findByStatusAndNextDueDateBetweenOrderByNextDueDateAsc(PolicyStatus status, LocalDate from, LocalDate to);

    @Query("""
            select p.plan.category as category, count(p) as count, coalesce(sum(p.annualPremium), 0) as premiumTotal
            from Policy p
            group by p.plan.category
            """)
    List<PolicyMixProjection> findPolicyMix();

    @Query("select count(p) from Policy p where p.customer.id = :customerId")
    long countByCustomerId(@Param("customerId") Long customerId);
}
