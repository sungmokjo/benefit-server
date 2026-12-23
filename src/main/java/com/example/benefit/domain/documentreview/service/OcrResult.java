package com.example.benefit.domain.documentreview.service;

/**
 * 읽은 글자와 신뢰도(0~1).
 *
 * @param title 서류 이름을 찾으려고 제목이 잘 읽히게 따로 읽은 글. 없으면 빈 글
 */
public record OcrResult(String text, double confidence, String title) {

    public OcrResult(String text, double confidence) {
        this(text, confidence, "");
    }
}
