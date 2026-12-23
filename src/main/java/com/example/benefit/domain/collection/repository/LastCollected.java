package com.example.benefit.domain.collection.repository;

import java.time.LocalDateTime;

/** 원천 정책 ID와 그 정책의 새 내용을 마지막으로 쌓은 시각. */
public record LastCollected(String sourceId, LocalDateTime collectedAt) {
}
