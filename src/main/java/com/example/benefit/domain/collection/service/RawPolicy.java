package com.example.benefit.domain.collection.service;

/** 원천 응답 한 건. payload는 원천 응답 원문(JSON·XML 문자열). */
public record RawPolicy(String sourceId, String payload) {
}
