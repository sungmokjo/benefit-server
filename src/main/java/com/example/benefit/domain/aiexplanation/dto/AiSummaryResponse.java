package com.example.benefit.domain.aiexplanation.dto;

import com.example.benefit.common.ai.AiFallbackReason;
import java.time.OffsetDateTime;
import java.util.List;

/** API-038 AI 설명. available=false면 AI 블록을 숨기고 원문만 보여준다. */
public record AiSummaryResponse(
        boolean available,
        String label,
        String labelText,
        List<String> summary3Lines,
        String plainTarget,
        String plainConditions,
        List<String> cautions,
        List<CitedSpan> citedSpans,
        OffsetDateTime generatedAt,
        AiFallbackReason fallbackReason
) {

    public static final String LABEL = "AI 설명";
    public static final String LABEL_TEXT = "AI가 원문을 쉽게 풀어 쓴 설명이에요. 정확한 기준은 원문을 확인하세요.";

    static final String MOCK_LABEL = "예시 설명";
    private static final String MOCK_LABEL_TEXT = "AI를 연결하기 전에 보여 드리는 예시예요. 원문의 앞부분을 그대로 옮겼으니 정확한 기준은 원문을 확인하세요.";

    public static AiSummaryResponse of(SummaryContent content, OffsetDateTime generatedAt) {
        return of(LABEL, LABEL_TEXT, content, generatedAt);
    }

    /** AI가 쓴 글이 아닌 예시(AI_PROVIDER=mock). */
    public static AiSummaryResponse mock(SummaryContent content, OffsetDateTime generatedAt) {
        return of(MOCK_LABEL, MOCK_LABEL_TEXT, content, generatedAt);
    }

    private static AiSummaryResponse of(String label, String labelText, SummaryContent content, OffsetDateTime generatedAt) {
        return new AiSummaryResponse(true, label, labelText, content.summary3Lines(), content.plainTarget(),
                content.plainConditions(), content.cautions(), content.citedSpans(), generatedAt, null);
    }

    public static AiSummaryResponse unavailable(AiFallbackReason reason) {
        return new AiSummaryResponse(false, LABEL, LABEL_TEXT, List.of(), null, null, List.of(), List.of(), null, reason);
    }
}
