package com.example.benefit.applicationguide.web;

import com.example.benefit.applicationguide.ApplicationStepAdminService;
import com.example.benefit.applicationguide.dto.ApplicationStepsRequest;
import com.example.benefit.applicationguide.dto.ApplicationStepsSaveResponse;
import com.example.benefit.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AdminApplicationStepController {

    private final ApplicationStepAdminService applicationStepAdminService;

    /** API-089 신청 단계 검수본 저장 (운영자) */
    @PutMapping("/api/v1/admin/policies/{policyId}/application-steps")
    public ApiResponse<ApplicationStepsSaveResponse> saveApplicationSteps(
            @PathVariable Long policyId,
            @Valid @RequestBody ApplicationStepsRequest request) {
        return ApiResponse.of(applicationStepAdminService.saveSteps(policyId, request));
    }
}
