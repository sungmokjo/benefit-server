package com.example.benefit.legal;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.web.BrowserCache;
import com.example.benefit.legal.dto.LegalDocument;
import com.example.benefit.legal.dto.LegalDocumentVersion;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 약관·정책 문서 API (S17·S02, 공개) / 담당: 이다원.
 * API-126 GET /api/v1/legal-documents/{type}, API-127 GET /api/v1/legal-documents/{type}/versions.
 * type: TERMS / PRIVACY_POLICY / PRIVACY_REQUIRED / SENSITIVE / NOTIFICATION / DOCUMENT_UPLOAD
 * (소문자·하이픈도 받는다. 예: privacy-policy)
 */
@RestController
@RequestMapping("/api/v1/legal-documents")
public class LegalDocumentController {

    private final LegalDocumentService legalDocumentService;

    public LegalDocumentController(LegalDocumentService legalDocumentService) {
        this.legalDocumentService = legalDocumentService;
    }

    /** API-126: 약관·정책 문서. version을 주면 그 버전(이전 버전 보기), 없으면 현재 시행 버전. */
    @BrowserCache(seconds = 60)
    @GetMapping("/{type}")
    public ApiResponse<LegalDocument> get(@PathVariable String type,
                                          @RequestParam(required = false) String version) {
        return ApiResponse.of(legalDocumentService.get(LegalDocumentType.from(type), version));
    }

    /** API-127: 이전 버전 목록(시행 예정 포함, 최신순). */
    @GetMapping("/{type}/versions")
    public ApiResponse<List<LegalDocumentVersion>> versions(@PathVariable String type) {
        return ApiResponse.of(legalDocumentService.versions(LegalDocumentType.from(type)));
    }
}
