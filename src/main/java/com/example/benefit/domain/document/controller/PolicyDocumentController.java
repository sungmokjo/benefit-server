package com.example.benefit.domain.document.controller;

import com.example.benefit.domain.document.dto.PolicyDocumentChecklistResponse;
import com.example.benefit.domain.document.service.PolicyDocumentService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "서류 준비", description = "정책별 필요 서류 체크리스트와 내 서류 준비 현황")
@RestController
@RequiredArgsConstructor
public class PolicyDocumentController {

    private final PolicyDocumentService policyDocumentService;

    /** API-042 필요 서류 체크리스트 (공개, 로그인 시 체크 상태·내게 필요 포함) */
    @GetMapping("/api/v1/policies/{policyId}/documents")
    public ApiResponse<PolicyDocumentChecklistResponse> getDocuments(
            @PathVariable Long policyId,
            @CurrentMemberId(required = false) Long memberId) {
        return ApiResponse.of(policyDocumentService.getChecklist(policyId, memberId));
    }
}
