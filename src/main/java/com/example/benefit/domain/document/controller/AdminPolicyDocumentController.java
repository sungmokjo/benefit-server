package com.example.benefit.domain.document.controller;

import com.example.benefit.domain.document.dto.PolicyDocumentsFillResponse;
import com.example.benefit.domain.document.dto.PolicyDocumentsRequest;
import com.example.benefit.domain.document.dto.PolicyDocumentsSaveResponse;
import com.example.benefit.domain.document.service.PolicyDocumentAdminService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.domain.document.dto.DocumentMastersResponse;
import com.example.benefit.domain.document.dto.PolicyDocumentsResponse;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
            Principal operator,
            @PathVariable Long policyId,
            @Valid @RequestBody PolicyDocumentsRequest request) {
        return ApiResponse.of(policyDocumentAdminService.replaceDocuments(policyId, request, operator.getName()));
    }

    /**
     * 정책 서류 목록 한꺼번에 자동으로 채우기 (운영자). 수집한 원문의 서류 문구를 나눠 모든 정책의 목록을 다시 만든다.
     * 운영자가 저장한 목록은 바꾸지 않고, 여러 번 불러도 결과가 같다. 정책이 많으면 수십 초 걸릴 수 있고, 그사이 연결이 끊겨도 끝까지 채운다
     */
    @PostMapping("/api/v1/admin/policy-documents/auto-fill")
    public ApiResponse<PolicyDocumentsFillResponse> fillDocuments(Principal principal) {
        return ApiResponse.of(policyDocumentAdminService.fillDocuments(principal.getName()));
    }
}
