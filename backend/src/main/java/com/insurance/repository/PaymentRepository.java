package com.insurance.repository;

import com.insurance.entity.Payment;
import com.insurance.entity.PaymentType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment> {

    boolean existsByPaymentReference(String paymentReference);

    @EntityGraph(attributePaths = {"policy", "policy.plan", "policy.customer", "claim", "recordedBy"})
    Optional<Payment> findWithDetailsById(Long id);

    @Override
    @EntityGraph(attributePaths = {"policy", "policy.plan", "policy.customer", "claim", "recordedBy"})
    org.springframework.data.domain.Page<Payment> findAll(org.springframework.data.jpa.domain.Specification<Payment> spec,
                                                          org.springframework.data.domain.Pageable pageable);

    @EntityGraph(attributePaths = {"policy", "policy.plan", "claim", "recordedBy"})
    List<Payment> findByPolicyIdOrderByPaymentDateDescIdDesc(Long policyId);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.paymentType = :type")
    BigDecimal sumAmountByType(@Param("type") PaymentType type);

    @Query(value = """
            select date_format(payment_date, '%Y-%m') as month, coalesce(sum(amount), 0) as total
            from payments
            where payment_type = 'PREMIUM' and payment_date >= :fromDate
            group by date_format(payment_date, '%Y-%m')
            order by month
            """, nativeQuery = true)
    List<MonthlyTotalProjection> monthlyPremiumTotals(@Param("fromDate") LocalDate fromDate);

    @Query(value = """
            select date_format(payment_date, '%Y-%m') as month, coalesce(sum(amount), 0) as total
            from payments
            where payment_type = 'CLAIM_SETTLEMENT' and payment_date >= :fromDate
            group by date_format(payment_date, '%Y-%m')
            order by month
            """, nativeQuery = true)
    List<MonthlyTotalProjection> monthlySettlementTotals(@Param("fromDate") LocalDate fromDate);
}
