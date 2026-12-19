package com.example.benefit.domain.documentreview.service;

import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

/**
 * 서류 글자 읽기. 글자 층이 있는 PDF(정부24 발급 PDF 등)는 서버 안에서 바로 읽고, 나머지는 OCR 엔진에 맡긴다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class DocumentTextReader {

    /** 이보다 짧으면 스캔 PDF로 보고 OCR로 넘긴다. */
    static final int MIN_PDF_TEXT_LENGTH = 30;

    private final OcrEngine ocrEngine;

    OcrResult read(byte[] content, DocumentFileType type) {
        if (type == DocumentFileType.PDF) {
            String text = pdfText(content);
            if (text != null && text.strip().length() >= MIN_PDF_TEXT_LENGTH) {
                return new OcrResult(text, 1.0);
            }
        }
        return ocrEngine.read(content, type);
    }

    private static String pdfText(byte[] content) {
        try (PDDocument document = Loader.loadPDF(content)) {
            return new PDFTextStripper().getText(document);
        } catch (IOException e) {
            // 암호화·손상 PDF — OCR로 넘긴다
            log.info("PDF text extraction failed: {}", e.getClass().getSimpleName());
            return null;
        }
    }
}
