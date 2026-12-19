package com.example.benefit.domain.aiexplanation.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** AI 생활 예시 본문. AI 출력 형식이자 캐시 형식. */
public record ExampleContent(
        @JsonPropertyDescription("이 사람의 상황에 빗댄 생활 예시 2~3개. 해요체") List<String> examples,
        @JsonPropertyDescription("주의사항 0~3개") List<String> cautions
) {
}
