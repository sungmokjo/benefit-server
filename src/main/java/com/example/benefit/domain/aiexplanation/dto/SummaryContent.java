package com.example.benefit.domain.aiexplanation.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** AI 설명 본문. AI 출력 형식이자 검증 통과 후 저장하는 형식이다. */
public record SummaryContent(
        @JsonPropertyDescription("정확히 3줄. 한 줄에 한 문장, 해요체") List<String> summary3Lines,
        @JsonPropertyDescription("누가 대상인지 쉬운 말로 한 문장") String plainTarget,
        @JsonPropertyDescription("조건을 쉬운 말로 풀어 쓴 한두 문장") String plainConditions,
        @JsonPropertyDescription("신청 전에 원문에서 확인할 점 0~3개") List<String> cautions,
        @JsonPropertyDescription("요약 각 줄의 근거 원문 구간. 줄마다 하나 이상") List<CitedSpan> citedSpans
) {
}
