package com.example.benefit.followup.dto;

import com.example.benefit.common.enums.UnknownReason;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-020 보완 질문 조회 응답 (ONB-04).
 * 판정에서 UNKNOWN이 된 조건을 보완하기 위해 추가로 묻는 질문 목록.
 */
public record FollowUpQuestionsResponse(List<FollowUpQuestion> questions) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FollowUpQuestion(
            String questionId,
            Long policyId,
            String conditionName,
            UnknownReason unknownReason,
            String question,
            AnswerType answerType,
            List<Option> options,
            OffsetDateTime askedAt,
            // 민감정보(장애·보훈·다문화·북한이탈주민·임신·출산) 질문인데 그 항목이 든 문구에 아직 동의하지 않았을 때만 true.
            // 이 경우 바로 답하지 말고 먼저 동의를 받아야 한다(answer는 저장을 막는다).
            Boolean requiresSensitiveConsent
    ) {
    }

    public record Option(String value, String label) {
    }

    public enum AnswerType {
        SINGLE_SELECT, NUMBER, AMOUNT, YEAR_MONTH, TEXT
    }
}
