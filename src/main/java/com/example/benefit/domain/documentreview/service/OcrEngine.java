package com.example.benefit.domain.documentreview.service;

/**
 * 이미지·스캔 PDF 글자 인식 포트. 원본(고유식별정보 포함)을 다루므로 구현은 국내 리전 OCR이나 자체 OCR을 쓴다.
 * 실패하면 {@link OcrUnavailableException}.
 */
public interface OcrEngine {

    /** 지금 읽을 수 있는지. 프로그램이 설치되지 않은 서버면 false이고, read는 항상 실패한다. */
    boolean available();

    OcrResult read(byte[] content, DocumentFileType type);
}
