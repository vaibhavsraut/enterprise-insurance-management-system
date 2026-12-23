package com.insurance.controller;

import com.insurance.dto.request.PlanRequest;
import com.insurance.dto.response.PlanResponse;
import com.insurance.service.PlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
@Tag(name = "Plans", description = "Insurance products (life, health, motor)")
public class PlanController {

    private final PlanService planService;

    @GetMapping
    @Operation(summary = "List insurance plans (active plans by default; admins may include inactive plans)")
    public List<PlanResponse> list(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return planService.list(includeInactive);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one insurance plan by id")
    public PlanResponse get(@PathVariable Long id) {
        return planService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a new insurance plan (ADMIN)")
    public PlanResponse create(@Valid @RequestBody PlanRequest request) {
        return planService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update an insurance plan (ADMIN). Existing policies keep their premium snapshot.")
    public PlanResponse update(@PathVariable Long id, @Valid @RequestBody PlanRequest request) {
        return planService.update(id, request);
    }
}
