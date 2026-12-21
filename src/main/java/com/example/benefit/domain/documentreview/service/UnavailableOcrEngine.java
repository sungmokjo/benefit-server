package com.example.benefit.domain.documentreview.service;

import org.springframework.stereotype.Component;

/**
 * OCR 엔진이 정해지기 전까지 쓰는 기본 구현. 글자 층이 있는 PDF는 OCR 없이 읽히고, 이미지·스캔본은 재촬영 요청(RETAKE_REQUIRED)이 된다.
 * 실제 엔진을 붙이면 이 클래스를 지운다.
 */
@Component
class UnavailableOcrEngine implements OcrEngine {

    @Override
    public OcrResult read(byte[] content, DocumentFileType type) {
        throw new OcrUnavailableException("No OCR engine is configured");
    }
}
