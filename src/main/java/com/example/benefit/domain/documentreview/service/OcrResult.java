package com.example.benefit.domain.documentreview.service;

/** 읽은 글자와 신뢰도(0~1). */
public record OcrResult(String text, double confidence) {
}
