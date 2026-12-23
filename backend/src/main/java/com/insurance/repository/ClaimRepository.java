package com.insurance.repository;

import com.insurance.entity.Claim;
import com.insurance.entity.ClaimStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ClaimRepository extends JpaRepository<Claim, Long>, JpaSpecificationExecutor<Claim> {

    boolean existsByClaimNumber(String claimNumber);

    long countByStatus(ClaimStatus status);

    @EntityGraph(attributePaths = {"policy", "policy.plan", "customer", "reviewer"})
    Optional<Claim> findWithDetailsById(Long id);

    @Override
    @EntityGraph(attributePaths = {"policy", "policy.plan", "customer", "reviewer"})
    org.springframework.data.domain.Page<Claim> findAll(org.springframework.data.jpa.domain.Specification<Claim> spec,
                                                         org.springframework.data.domain.Pageable pageable);

    @EntityGraph(attributePaths = {"policy", "policy.plan", "customer", "reviewer"})
    List<Claim> findByPolicyIdOrderBySubmittedAtDescIdDesc(Long policyId);

    @Query("select c.status as status, count(c) as count from Claim c group by c.status")
    List<StatusCountProjection> countGroupedByStatus();

    @Query("select coalesce(sum(c.claimedAmount), 0) from Claim c")
    BigDecimal sumClaimedAmount();

    @Query("select coalesce(sum(c.approvedAmount), 0) from Claim c where c.status in :statuses")
    BigDecimal sumApprovedAmount(@Param("statuses") Collection<ClaimStatus> statuses);
}
