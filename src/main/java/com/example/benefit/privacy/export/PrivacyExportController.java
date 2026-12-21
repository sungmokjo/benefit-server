package com.example.benefit.privacy.export;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.privacy.export.dto.ExportCreateRequest;
import com.example.benefit.privacy.export.dto.ExportStatusResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.nio.charset.StandardCharsets;

/**
 * 개인정보 내보내기 API (PRF-02, S12) / 담당: 이다원.
 * API-023 POST /api/v1/me/privacy/exports, API-024 GET /api/v1/me/privacy/exports/{exportId} (회원),
 * 다운로드 GET /api/v1/privacy/exports/{exportId}/download?token= (공개 — 1회용 토큰으로 확인).
 */
@RestController
public class PrivacyExportController {

    private final PrivacyExportService exportService;

    public PrivacyExportController(PrivacyExportService exportService) {
        this.exportService = exportService;
    }

    /** API-023: 내보내기 요청. 202로 바로 응답하고 파일은 따로 만든다. */
    @PostMapping("/api/v1/me/privacy/exports")
    public ResponseEntity<ApiResponse<ExportStatusResponse>> request(
            @Valid @RequestBody ExportCreateRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
        PrivacyExportService.Snapshot s = exportService.request(CurrentMember.id(), request, idempotencyKey);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.of(toResponse(s)));
    }

    /** API-024: 상태·다운로드 링크. */
    @GetMapping("/api/v1/me/privacy/exports/{exportId}")
    public ApiResponse<ExportStatusResponse> status(@PathVariable Long exportId) {
        return ApiResponse.of(toResponse(exportService.status(CurrentMember.id(), exportId)));
    }

    /** API-024의 downloadUrl. 로그인 없이 링크로 받는다. */
    @GetMapping("/api/v1/privacy/exports/{exportId}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long exportId,
                                           @RequestParam(required = false) String token) {
        PrivacyExportService.ExportFile file = exportService.download(exportId, token);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename(), StandardCharsets.UTF_8).build().toString())
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(file.contentType() + ";charset=UTF-8"))
                .body(file.content());
    }

    private static ExportStatusResponse toResponse(PrivacyExportService.Snapshot s) {
        String url = s.token() == null ? null : ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/privacy/exports/{exportId}/download")
                .queryParam("token", s.token())
                .buildAndExpand(s.exportId())
                .toUriString();
        return new ExportStatusResponse(s.exportId(), s.status(), url, s.expiresAt());
    }
}
