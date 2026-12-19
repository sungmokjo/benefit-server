package com.example.benefit.domain.aiexplanation.repository;

import java.time.LocalDateTime;

/** 정책별 AI 설명 캐시 한 행. sourceHash는 원문 + 프롬프트 버전의 해시. */
public record PolicyAiSummary(Long policyId, String sourceHash, SummaryStatus status, String contentJson,
                              String failureDetail, LocalDateTime generatedAt, LocalDateTime updatedAt) {
}
