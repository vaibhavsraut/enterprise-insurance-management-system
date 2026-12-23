package com.insurance.repository.spec;

import com.insurance.entity.Payment;
import com.insurance.entity.PaymentType;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class PaymentSpecifications {

    private PaymentSpecifications() {
    }

    public static Specification<Payment> filter(Long customerId, Long policyId, PaymentType paymentType) {
        return (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (customerId != null) {
                predicates.add(cb.equal(root.get("policy").get("customer").get("id"), customerId));
            }
            if (policyId != null) {
                predicates.add(cb.equal(root.get("policy").get("id"), policyId));
            }
            if (paymentType != null) {
                predicates.add(cb.equal(root.get("paymentType"), paymentType));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }
}
