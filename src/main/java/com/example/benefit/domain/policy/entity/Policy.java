package com.example.benefit.domain.policy.entity;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 정책 기본 정보와 원문 필드. 원문 필드는 수집(DAT-01) 정규화본이며 화면·AI 설명의 근거가 된다.
 *
 * @param amountValue 구조화한 금액(원). 금액이 정해지지 않았으면 null
 * @param amountExact 정액이면 true, '최대 OO원'이면 false
 */
@Table("policies")
public record Policy(
        @Id Long id,
        String name,
        String organization,
        LocalDateTime applyStartAt,
        LocalDateTime applyEndAt,
        boolean applyAlwaysOpen,
        String applyPeriodText,
        String sourceUrl,
        PolicyType policyType,
        String targetText,
        String selectionCriteria,
        String supportContent,
        String amountText,
        Long amountValue,
        AmountCycle amountCycle,
        boolean amountExact,
        String supportPeriodText
) {

    /** 원문 필드 키 → 내용(값이 있는 것만, 화면 순서). AI 인용·용어 위치의 field 값으로 쓴다. */
    public Map<String, String> sourceTexts() {
        Map<String, String> texts = new LinkedHashMap<>();
        put(texts, "target", targetText);
        put(texts, "selectionCriteria", selectionCriteria);
        put(texts, "supportContent", supportContent);
        put(texts, "amountText", amountText);
        put(texts, "supportPeriod", supportPeriodText);
        put(texts, "applyPeriod", applyPeriodText);
        return texts;
    }

    private static void put(Map<String, String> texts, String key, String value) {
        if (value != null && !value.isBlank()) {
            texts.put(key, value.strip());
        }
    }
}
