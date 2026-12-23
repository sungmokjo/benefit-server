package com.example.benefit.domain.document.controller;

import com.example.benefit.domain.document.dto.PolicyDocumentsRequest;
import com.example.benefit.domain.document.dto.PolicyDocumentsSaveResponse;
import com.example.benefit.domain.document.service.PolicyDocumentAdminService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.domain.document.dto.DocumentMastersResponse;
import com.example.benefit.domain.document.dto.PolicyDocumentsResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "운영자 - 정책 서류·신청 단계", description = "정책 서류 정규화와 신청 단계 검수본 조회·저장")
@RestController
@RequiredArgsConstructor
public class AdminPolicyDocumentController {

    private final PolicyDocumentAdminService policyDocumentAdminService;

    /** 고를 수 있는 서류 목록 (운영자). 정책 서류를 저장할 때 넣는 documentId를 여기서 고른다 */
    @GetMapping("/api/v1/admin/documents")
    public ApiResponse<DocumentMastersResponse> getDocumentMasters() {
        return ApiResponse.of(policyDocumentAdminService.getDocumentMasters());
    }

    /** 저장된 정책 서류 조회 (운영자). 자동 판정 규칙(conditionRule)까지 준다. 저장은 전체를 교체하므로 먼저 조회해서 고친다 */
    @GetMapping("/api/v1/admin/policies/{policyId}/documents")
    public ApiResponse<PolicyDocumentsResponse> getDocuments(@PathVariable Long policyId) {
        return ApiResponse.of(policyDocumentAdminService.getDocuments(policyId));
    }

    /** API-088 정책 서류 정규화 (운영자) */
    @PutMapping("/api/v1/admin/policies/{policyId}/documents")
    public ApiResponse<PolicyDocumentsSaveResponse> replaceDocuments(
            @PathVariable Long policyId,
            @Valid @RequestBody PolicyDocumentsRequest request) {
        return ApiResponse.of(policyDocumentAdminService.replaceDocuments(policyId, request));
    }
}
