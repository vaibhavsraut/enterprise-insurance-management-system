package com.insurance.controller;

import com.insurance.dto.request.PolicyCreateRequest;
import com.insurance.dto.request.PolicyStatusUpdateRequest;
import com.insurance.dto.response.PageResponse;
import com.insurance.dto.response.PolicyDetail;
import com.insurance.dto.response.PolicySummary;
import com.insurance.entity.PolicyCategory;
import com.insurance.entity.PolicyStatus;
import com.insurance.service.PolicyService;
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
@RequestMapping("/api/policies")
@RequiredArgsConstructor
@Tag(name = "Policies", description = "Policy issuance, lookup and lifecycle")
public class PolicyController {

    private final PolicyService policyService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Issue a policy (customer for self; agent/admin must pass customerId)")
    public PolicyDetail issue(@Valid @RequestBody PolicyCreateRequest request) {
        return policyService.issue(request);
    }

    @GetMapping
    @Operation(summary = "List policies with pagination, sorting and filters. Customers see only their own policies.")
    public PageResponse<PolicySummary> list(
            @RequestParam(required = false) PolicyStatus status,
            @RequestParam(required = false) PolicyCategory category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String sort) {
        return policyService.list(status, category, search, customerId, page, size, sort);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get policy details with premium breakdown and nominees")
    public PolicyDetail get(@PathVariable Long id) {
        return policyService.get(id);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('AGENT','ADMIN')")
    @Operation(summary = "Change the policy status (AGENT/ADMIN). Allowed: ACTIVE <-> LAPSED, and ACTIVE/LAPSED -> CANCELLED or EXPIRED.")
    public PolicyDetail updateStatus(@PathVariable Long id, @Valid @RequestBody PolicyStatusUpdateRequest request) {
        return policyService.updateStatus(id, request.status());
    }
}
