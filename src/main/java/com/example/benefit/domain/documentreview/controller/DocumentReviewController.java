package com.example.benefit.domain.documentreview.controller;

import com.example.benefit.domain.documentreview.dto.DocumentReviewListResponse;
import com.example.benefit.domain.documentreview.dto.DocumentReviewResponse;
import com.example.benefit.domain.documentreview.dto.DocumentReviewSubmitResponse;
import com.example.benefit.domain.documentreview.service.DocumentReviewService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class DocumentReviewController {

    private final DocumentReviewService documentReviewService;

    /** API-045 서류 업로드·검토 요청 (회원, 서류 업로드 동의) */
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PostMapping(value = "/api/v1/me/document-reviews", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<DocumentReviewSubmitResponse> submit(@CurrentMemberId Long memberId,
                                                            @RequestParam("file") MultipartFile file,
                                                            @RequestParam Long policyId,
                                                            @RequestParam(required = false) Long documentIdHint,
                                                            @RequestParam(required = false) Integer retentionDays) {
        return ApiResponse.of(documentReviewService.submit(memberId, file, policyId, documentIdHint, retentionDays));
    }

    /**
     * 내 검토 목록 — 서류 사전 검토 화면의 결과 목록 (회원, 노션 API 목록에 번호 없음)
     *
     * @param policyId 이 정책의 검토만(빠진 서류 목록도 준다). 비우면 모든 정책의 검토
     */
    @GetMapping("/api/v1/me/document-reviews")
    public ApiResponse<DocumentReviewListResponse> list(@CurrentMemberId Long memberId,
                                                        @RequestParam(required = false) Long policyId) {
        return ApiResponse.of(documentReviewService.list(memberId, policyId));
    }

    /** API-046 검토 결과 조회 (회원) */
    @GetMapping("/api/v1/me/document-reviews/{reviewId}")
    public ApiResponse<DocumentReviewResponse> get(@CurrentMemberId Long memberId, @PathVariable Long reviewId) {
        return ApiResponse.of(documentReviewService.get(memberId, reviewId));
    }

    /** API-047 검토 서류 삭제 (회원) */
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/api/v1/me/document-reviews/{reviewId}")
    public void delete(@CurrentMemberId Long memberId, @PathVariable Long reviewId) {
        documentReviewService.delete(memberId, reviewId);
    }
}
