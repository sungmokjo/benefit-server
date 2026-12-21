package com.example.benefit.privacy.export;

import com.example.benefit.privacy.export.dto.ExportCreateRequest;

import java.time.OffsetDateTime;

/**
 * 개인정보 내보내기 서비스 계약 (PRF-02, API-023·024).
 */
public interface PrivacyExportService {

    /**
     * API-023: 내보내기 요청. 파일은 커밋 후 비동기로 만든다.
     * 같은 Idempotency-Key면 기존 요청을, 만드는 중인 요청이 있으면 그 요청을 돌려준다.
     */
    Snapshot request(Long memberId, ExportCreateRequest request, String idempotencyKey);

    /**
     * API-024: 상태 조회. READY면 새 1회용 다운로드 토큰을 발급한다(이전 링크는 무효).
     * 남의 ID·없는 ID면 404 NOT_FOUND, 기한이 지났으면 410 EXPORT_EXPIRED.
     */
    Snapshot status(Long memberId, Long exportId);

    /** 다운로드 링크: 토큰이 맞으면 파일을 주고 토큰을 지운다. 틀리면 404, 기한이 지났으면 410. */
    ExportFile download(Long exportId, String token);

    /** token은 READY 상태 조회 때만 있다. */
    record Snapshot(Long exportId, ExportStatus status, String token, OffsetDateTime expiresAt) {
    }

    record ExportFile(String filename, String contentType, byte[] content) {
    }
}
