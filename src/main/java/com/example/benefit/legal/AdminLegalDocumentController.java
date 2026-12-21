package com.example.benefit.legal;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.legal.dto.LegalDocument;
import com.example.benefit.legal.dto.LegalDocumentCreateRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

/**
 * 운영자 약관·정책 문서 등록 API (명세 외, ADMIN 전용) / 담당: 이다원.
 * POST /api/v1/admin/legal-documents — 개정 문구를 새 버전으로 등록한다.
 * 배포·마이그레이션 없이 문구를 바꿀 수 있고, 시행일이 되면 API-126이 자동으로 새 버전을 내려준다.
 */
@RestController
@RequestMapping("/api/v1/admin/legal-documents")
public class AdminLegalDocumentController {

    private final LegalDocumentService legalDocumentService;

    public AdminLegalDocumentController(LegalDocumentService legalDocumentService) {
        this.legalDocumentService = legalDocumentService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<LegalDocument>> create(@Valid @RequestBody LegalDocumentCreateRequest request) {
        LegalDocument created = legalDocumentService.create(request);
        URI location = UriComponentsBuilder.fromPath("/api/v1/legal-documents/{type}")
                .queryParam("version", created.version())
                .buildAndExpand(created.type().name().toLowerCase().replace('_', '-')).toUri();
        return ResponseEntity.created(location).body(ApiResponse.of(created));
    }
}
