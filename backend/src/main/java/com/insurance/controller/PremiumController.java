package com.insurance.controller;

import com.insurance.dto.request.PremiumQuoteRequest;
import com.insurance.dto.response.PremiumBreakdown;
import com.insurance.service.PremiumService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/premium")
@RequiredArgsConstructor
@Tag(name = "Premium", description = "Rule-based premium calculator")
public class PremiumController {

    private final PremiumService premiumService;

    @PostMapping("/quote")
    @Operation(summary = "Calculate a premium and return the full factor-by-factor breakdown")
    public PremiumBreakdown quote(@Valid @RequestBody PremiumQuoteRequest request) {
        return premiumService.quote(request);
    }
}
