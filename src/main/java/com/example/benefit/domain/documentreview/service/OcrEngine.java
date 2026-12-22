package com.example.benefit.domain.documentreview.service;

/**
 * 이미지·스캔 PDF 글자 인식 포트. 원본(고유식별정보 포함)을 다루므로 구현은 국내 리전 OCR이나 자체 OCR을 쓴다.
 * 실패하면 {@link OcrUnavailableException}.
 */
public interface OcrEngine {

    OcrResult read(byte[] content, DocumentFileType type);
}
