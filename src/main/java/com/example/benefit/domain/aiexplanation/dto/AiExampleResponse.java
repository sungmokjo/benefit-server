package com.example.benefit.domain.aiexplanation.dto;

import com.example.benefit.common.ai.AiFallbackReason;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-040 AI 생활 예시. basedOn은 AI에 보낸 일반화한 속성(이름·연락처·정확한 금액은 보내지 않는다).
 * available=false면 원문 조건 목록을 대신 보여준다.
 */
public record AiExampleResponse(
        boolean available,
        String label,
        List<String> examples,
        List<String> cautions,
        List<String> basedOn,
        OffsetDateTime cachedUntil,
        AiFallbackReason fallbackReason,
        List<FollowUpQuestion> followUpQuestions
) {

    public static AiExampleResponse of(ExampleContent content, List<String> basedOn, OffsetDateTime cachedUntil) {
        return new AiExampleResponse(true, AiSummaryResponse.LABEL, content.examples(), content.cautions(), basedOn,
                cachedUntil, null, List.of());
    }

    /** AI가 쓴 글이 아닌 예시(AI_PROVIDER=mock). 저장하지 않는다. */
    public static AiExampleResponse mock(ExampleContent content, List<String> basedOn) {
        return new AiExampleResponse(true, AiSummaryResponse.MOCK_LABEL, content.examples(), content.cautions(), basedOn,
                null, null, List.of());
    }

    public static AiExampleResponse unavailable(AiFallbackReason reason, List<String> basedOn, List<FollowUpQuestion> questions) {
        return new AiExampleResponse(false, AiSummaryResponse.LABEL, List.of(), List.of(), basedOn, null, reason, questions);
    }
}
