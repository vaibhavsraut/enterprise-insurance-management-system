package com.insurance.controller;

import com.insurance.dto.request.NomineeRequest;
import com.insurance.dto.response.NomineeResponse;
import com.insurance.service.NomineeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/policies/{policyId}/nominees")
@RequiredArgsConstructor
@Tag(name = "Nominees", description = "Nominee management for a policy")
public class NomineeController {

    private final NomineeService nomineeService;

    @GetMapping
    @Operation(summary = "List nominees of a policy")
    public List<NomineeResponse> list(@PathVariable Long policyId) {
        return nomineeService.list(policyId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a nominee. The total of all nominee shares may not exceed 100%.")
    public NomineeResponse add(@PathVariable Long policyId, @Valid @RequestBody NomineeRequest request) {
        return nomineeService.add(policyId, request);
    }

    @PutMapping("/{nomineeId}")
    @Operation(summary = "Edit a nominee. The total of all nominee shares may not exceed 100%.")
    public NomineeResponse update(@PathVariable Long policyId, @PathVariable Long nomineeId,
                                  @Valid @RequestBody NomineeRequest request) {
        return nomineeService.update(policyId, nomineeId, request);
    }

    @DeleteMapping("/{nomineeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a nominee")
    public void remove(@PathVariable Long policyId, @PathVariable Long nomineeId) {
        nomineeService.remove(policyId, nomineeId);
    }
}
