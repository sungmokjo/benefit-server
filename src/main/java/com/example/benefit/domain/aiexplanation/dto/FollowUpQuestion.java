package com.example.benefit.domain.aiexplanation.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** 보완 질문(API-020과 같은 형식). answerType: SINGLE_SELECT, NUMBER, AMOUNT, YEAR_MONTH, TEXT */
public record FollowUpQuestion(String questionId, Long policyId, String conditionName, String unknownReason,
                               String question, String answerType, List<Option> options, OffsetDateTime askedAt) {

    public record Option(String value, String label) {
    }
}
