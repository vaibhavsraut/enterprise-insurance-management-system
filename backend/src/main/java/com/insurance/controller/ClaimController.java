package com.insurance.controller;

import com.insurance.dto.request.ClaimCreateRequest;
import com.insurance.dto.request.ClaimStatusUpdateRequest;
import com.insurance.dto.response.ClaimResponse;
import com.insurance.dto.response.PageResponse;
import com.insurance.entity.ClaimStatus;
import com.insurance.service.ClaimService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claims")
@RequiredArgsConstructor
@Tag(name = "Claims", description = "Claim submission, review workflow and history")
public class ClaimController {

    private final ClaimService claimService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Submit a claim on an ACTIVE policy (CUSTOMER, own policies only)")
    public ClaimResponse submit(@Valid @RequestBody ClaimCreateRequest request) {
        return claimService.submit(request);
    }

    @GetMapping
    @Operation(summary = "List claims with pagination and filters (status, policyId). Customers see only their own claims.")
    public PageResponse<ClaimResponse> list(
            @RequestParam(required = false) ClaimStatus status,
            @RequestParam(required = false) Long policyId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String sort) {
        return claimService.list(status, policyId, page, size, sort);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one claim")
    public ClaimResponse get(@PathVariable Long id) {
        return claimService.get(id);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('AGENT','ADMIN')")
    @Operation(summary = "Move a claim through review: SUBMITTED -> UNDER_REVIEW -> APPROVED or REJECTED (AGENT/ADMIN). Claims settle through a CLAIM_SETTLEMENT payment.")
    public ClaimResponse updateStatus(@PathVariable Long id, @Valid @RequestBody ClaimStatusUpdateRequest request) {
        return claimService.updateStatus(id, request);
    }
}
