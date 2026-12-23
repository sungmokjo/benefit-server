package com.example.benefit.domain.documentreview.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

class DocumentTextReaderTest {

    private final DocumentTextReader reader = new DocumentTextReader((content, type) -> {
        throw new OcrUnavailableException("no ocr");
    });

    @Test
    void 글자_층이_있는_PDF는_OCR_없이_읽는다() throws IOException {
        byte[] pdf = pdfWithText("Certificate of enrollment. Issued on 2026-12-10 for the applicant.");

        OcrResult result = reader.read(pdf, DocumentFileType.detect(pdf).orElseThrow());

        assertThat(result.confidence()).isEqualTo(1.0);
        assertThat(result.text()).contains("Issued on 2026-12-10");
    }

    @Test
    void 글자가_없는_PDF와_이미지는_OCR로_넘긴다() throws IOException {
        byte[] pdf = pdfWithText("");

        assertThatThrownBy(() -> reader.read(pdf, DocumentFileType.PDF)).isInstanceOf(OcrUnavailableException.class);
        assertThatThrownBy(() -> reader.read(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, DocumentFileType.JPEG))
                .isInstanceOf(OcrUnavailableException.class);
    }

    @Test
    void 파일_형식은_앞부분_바이트로_판별한다() {
        assertThat(DocumentFileType.detect("%PDF-1.4".getBytes())).contains(DocumentFileType.PDF);
        assertThat(DocumentFileType.detect(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})).contains(DocumentFileType.JPEG);
        assertThat(DocumentFileType.detect("GIF89a".getBytes())).isEmpty();
    }

    @Test
    void 주민등록번호는_성별_자리까지만_남긴다() {
        IdentifierMasker.Masked masked = IdentifierMasker.mask("본인 900101-1234567 / 자녀 2003033456789 / 면허 11-22-333333-44");

        assertThat(masked.text()).isEqualTo("본인 900101-1****** / 자녀 200303-3****** / 면허 11-22-******-**");
        assertThat(masked.identifierCount()).isEqualTo(2);
    }

    @Test
    void 붙임표나_전각_하이픈으로_적은_번호와_여권번호도_가린다() {
        assertThat(IdentifierMasker.mask("900101\u20131234567 / 900101\uFF0D1234567 / 900101 \u2212 1234567").text())
                .doesNotContain("1234567").contains("900101-1******");
        assertThat(IdentifierMasker.mask("11\u201322\u2013333333\u201344").text()).isEqualTo("11-22-******-**");
        assertThat(IdentifierMasker.mask("여권 M12345678, M123A4567 / 문서번호 AM12345678, M1234567").text())
                .isEqualTo("여권 M********, M******** / 문서번호 AM12345678, M1234567");
    }

    private static byte[] pdfWithText(String text) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            if (!text.isEmpty()) {
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    stream.newLineAtOffset(50, 700);
                    stream.showText(text);
                    stream.endText();
                }
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}
