package com.insurance.controller;

import com.insurance.dto.request.PaymentCreateRequest;
import com.insurance.dto.response.PageResponse;
import com.insurance.dto.response.PaymentResponse;
import com.insurance.entity.PaymentType;
import com.insurance.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Tag(name = "Payments", description = "Premium payments, claim settlements and receipts")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record a PREMIUM payment or a CLAIM_SETTLEMENT. Customers may pay premiums for their own policies; only staff can settle claims.")
    public PaymentResponse record(@Valid @RequestBody PaymentCreateRequest request) {
        return paymentService.record(request);
    }

    @GetMapping
    @Operation(summary = "List payments with pagination and filters (type, policyId). Customers see only payments for their own policies.")
    public PageResponse<PaymentResponse> list(
            @RequestParam(required = false) PaymentType type,
            @RequestParam(required = false) Long policyId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String sort) {
        return paymentService.list(type, policyId, page, size, sort);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one payment / receipt")
    public PaymentResponse get(@PathVariable Long id) {
        return paymentService.get(id);
    }
}
