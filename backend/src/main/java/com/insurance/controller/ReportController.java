package com.insurance.controller;

import com.insurance.dto.response.ClaimsReport;
import com.insurance.dto.response.MonthlyReport;
import com.insurance.dto.response.PolicyMixReport;
import com.insurance.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Reports", description = "Analytics reports (ADMIN)")
public class ReportController {

    private final DashboardService dashboardService;

    @GetMapping("/monthly")
    @Operation(summary = "Monthly premium collection and claim settlements for the last N months (1-24)")
    public MonthlyReport monthly(@RequestParam(defaultValue = "12") int months) {
        return dashboardService.monthlyReport(months);
    }

    @GetMapping("/claims")
    @Operation(summary = "Claims ratio and approval rate report")
    public ClaimsReport claims() {
        return dashboardService.claimsReport();
    }

    @GetMapping("/policy-mix")
    @Operation(summary = "Policy mix and annualised premium by category")
    public PolicyMixReport policyMix() {
        return dashboardService.policyMixReport();
    }
}
