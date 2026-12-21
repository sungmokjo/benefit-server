package com.example.benefit.privacy.export;

/** 내보내기 요청 저장 후 발행 — 커밋되면 파일을 만든다. */
public record PrivacyExportRequestedEvent(Long exportId) {
}
