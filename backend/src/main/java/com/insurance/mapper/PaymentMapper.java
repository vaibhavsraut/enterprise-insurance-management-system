package com.insurance.mapper;

import com.insurance.dto.response.PaymentResponse;
import com.insurance.entity.Payment;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

    public PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getPaymentReference(),
                payment.getPaymentType(),
                payment.getPolicy().getId(),
                payment.getPolicy().getPolicyNumber(),
                payment.getClaim() != null ? payment.getClaim().getId() : null,
                payment.getClaim() != null ? payment.getClaim().getClaimNumber() : null,
                payment.getAmount(),
                payment.getMethod(),
                payment.getStatus(),
                payment.getPaymentDate(),
                payment.getNotes(),
                payment.getRecordedBy().getId(),
                payment.getRecordedBy().getFullName(),
                payment.getCreatedAt());
    }
}
