package com.example.benefit.domain.document.controller;

import com.example.benefit.domain.document.dto.PolicyDocumentsRequest;
import com.example.benefit.domain.document.dto.PolicyDocumentsSaveResponse;
import com.example.benefit.domain.document.service.PolicyDocumentAdminService;
import com.example.benefit.common.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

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
