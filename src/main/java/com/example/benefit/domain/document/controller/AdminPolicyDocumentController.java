package com.example.benefit.domain.document.controller;

import com.example.benefit.domain.document.dto.PolicyDocumentsRequest;
import com.example.benefit.domain.document.dto.PolicyDocumentsSaveResponse;
import com.example.benefit.domain.document.service.PolicyDocumentAdminService;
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
public class AdminPolicyDocumentController {

    private final PolicyDocumentAdminService policyDocumentAdminService;

    /** API-088 정책 서류 정규화 (운영자) */
    @PutMapping("/api/v1/admin/policies/{policyId}/documents")
    public ApiResponse<PolicyDocumentsSaveResponse> replaceDocuments(
            @PathVariable Long policyId,
            @Valid @RequestBody PolicyDocumentsRequest request) {
        return ApiResponse.of(policyDocumentAdminService.replaceDocuments(policyId, request));
    }
}
