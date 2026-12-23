package com.example.benefit.domain.document.controller;

import com.example.benefit.domain.document.dto.DocumentCheckRequest;
import com.example.benefit.domain.document.dto.DocumentCheckResponse;
import com.example.benefit.domain.document.dto.MyDocumentsResponse;
import com.example.benefit.domain.document.service.MyDocumentService;
import com.example.benefit.domain.document.service.PolicyDocumentService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "서류 준비", description = "정책별 필요 서류 체크리스트와 내 서류 준비 현황")
@RestController
@RequiredArgsConstructor
public class MyDocumentController {

    private final PolicyDocumentService policyDocumentService;
    private final MyDocumentService myDocumentService;

    /** API-043 서류 준비 체크 (회원) */
    @PutMapping("/api/v1/me/policies/{policyId}/documents/{documentId}")
    public ApiResponse<DocumentCheckResponse> checkDocument(
            @CurrentMemberId Long memberId,
            @PathVariable Long policyId,
            @PathVariable Long documentId,
            @Valid @RequestBody DocumentCheckRequest request) {
        return ApiResponse.of(policyDocumentService.saveCheck(memberId, policyId, documentId, request.checked()));
    }

    /**
     * API-044 서류 준비 현황 (정책 통합, 회원)
     *
     * @param policyIds 볼 정책 ID, 쉼표로 구분(최대 50개). 없으면 신청 중·관심·서류를 체크한 정책 순으로 모은다(받는 중인 정책은 뺀다)
     */
    @GetMapping("/api/v1/me/documents")
    public ApiResponse<MyDocumentsResponse> getMyDocuments(
            @CurrentMemberId Long memberId,
            @RequestParam(required = false) String policyIds) {
        return ApiResponse.of(myDocumentService.getMyDocuments(memberId, PolicyIdsParameter.parse(policyIds)));
    }
}
