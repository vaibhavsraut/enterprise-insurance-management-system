package com.insurance.controller;

import com.insurance.dto.response.ClaimResponse;
import com.insurance.service.ClaimService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/policies/{policyId}/claims")
@RequiredArgsConstructor
@Tag(name = "Claims", description = "Claim submission, review workflow and history")
public class PolicyHistoryController {

    private final ClaimService claimService;

    @GetMapping
    @Operation(summary = "Claim history of one policy, newest first")
    public List<ClaimResponse> claimsOfPolicy(@PathVariable Long policyId) {
        return claimService.listByPolicy(policyId);
    }
}
