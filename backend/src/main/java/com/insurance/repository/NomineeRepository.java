package com.insurance.repository;

import com.insurance.entity.Nominee;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NomineeRepository extends JpaRepository<Nominee, Long> {

    List<Nominee> findByPolicyIdOrderByIdAsc(Long policyId);

    long countByPolicyId(Long policyId);
}
