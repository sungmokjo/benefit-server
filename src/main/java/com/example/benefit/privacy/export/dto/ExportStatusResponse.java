package com.example.benefit.privacy.export.dto;

import com.example.benefit.privacy.export.ExportStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;

/**
 * API-023·024 내보내기 상태. READY일 때만 downloadUrl(1회용)·expiresAt(준비 후 24시간)이 있다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExportStatusResponse(Long exportId, ExportStatus status, String downloadUrl, OffsetDateTime expiresAt) {
}
