package com.example.benefit.domain.applicationguide.controller;

import com.example.benefit.domain.applicationguide.dto.ApplicationStepsRequest;
import com.example.benefit.domain.applicationguide.dto.ApplicationStepsSaveResponse;
import com.example.benefit.domain.applicationguide.service.ApplicationStepAdminService;
import com.example.benefit.common.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "운영자 - 정책 서류·신청 단계", description = "정책 서류 정규화와 신청 단계 검수본 저장")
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
