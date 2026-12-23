package com.example.benefit.domain.documentreview.ocr;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 사진·스캔 PDF를 읽는 프로그램. 원본(고유식별정보 포함)을 밖으로 보내지 않으려고 서버에 설치한 것을 쓴다.
 *
 * @param tesseract 글자 인식 프로그램(한국어 kor, 방향 osd 데이터가 있어야 한다)
 * @param pdftoppm  스캔 PDF의 쪽을 그림으로 바꾸는 프로그램(poppler-utils)
 * @param runWith   프로그램 앞에 붙일 명령. 권한 없는 계정·메모리 제한으로 실행할 때 쓴다. 비우면 그냥 실행한다
 */
@ConfigurationProperties("benefit.document-review.ocr")
public record OcrProperties(
        @DefaultValue("tesseract") String tesseract,
        @DefaultValue("pdftoppm") String pdftoppm,
        @DefaultValue("") String runWith
) {

    List<String> prefix() {
        return runWith.isBlank() ? List.of() : List.of(runWith.strip().split("\\s+"));
    }
}
