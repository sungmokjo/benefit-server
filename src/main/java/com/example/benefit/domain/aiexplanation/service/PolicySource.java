package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.domain.policy.entity.Policy;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AI에 보내는 정책 원문 묶음. 원문은 지시가 아니라 데이터임을 태그로 구분한다.
 *
 * @param tooShort 지원 내용·대상 같은 원문이 너무 짧아 풀어 쓸 것이 없는지
 */
record PolicySource(String name, Map<String, String> fields, boolean tooShort) {

    /** 이보다 짧으면 풀어 쓸 내용이 없다고 본다. */
    static final int MIN_SOURCE_LENGTH = 50;

    private static final String APPLY_PERIOD = "applyPeriod";
    private static final String APPLY_METHOD = "applyMethod";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.M.d");

    /**
     * 신청 기간은 원문 글이 없으면 날짜로 채운다. 신청 기간과 방법까지 있어야 '언제·어떻게 신청하는지'를 쓸 수 있다.
     *
     * @param applyMethod 신청 방법 원문. 없으면 null
     */
    static PolicySource of(Policy policy, String applyMethod) {
        Map<String, String> texts = policy.sourceTexts();
        Map<String, String> fields = new LinkedHashMap<>(texts);
        String period = periodOf(policy);
        if (!period.isEmpty()) {
            fields.putIfAbsent(APPLY_PERIOD, period);
        }
        if (applyMethod != null && !applyMethod.isBlank()) {
            fields.put(APPLY_METHOD, applyMethod.strip());
        }
        return new PolicySource(policy.getName(), fields,
                texts.values().stream().mapToInt(String::length).sum() < MIN_SOURCE_LENGTH);
    }

    /** "상시 신청", "2026.1.1 ~ 2026.12.30", "~ 2026.12.30". 기간을 모르면 빈 글. */
    private static String periodOf(Policy policy) {
        if (policy.isApplyAlwaysOpen()) {
            return "상시 신청";
        }
        LocalDateTime start = policy.getApplyStartAt();
        LocalDateTime end = policy.getApplyEndAt();
        if (start == null && end == null) {
            return "";
        }
        return ((start == null ? "" : DATE.format(start)) + " ~ " + (end == null ? "" : DATE.format(end))).strip();
    }

    /** AI가 쓴 숫자와 견줄 글. 정책 이름에 적힌 연도·나이도 원문이다. */
    List<String> texts() {
        List<String> texts = new ArrayList<>(fields.values());
        texts.add(name);
        return texts;
    }

    String toPromptBlock() {
        String body = fields.entrySet().stream()
                .map(entry -> "<field name=\"" + entry.getKey() + "\">" + entry.getValue() + "</field>")
                .collect(Collectors.joining("\n"));
        return "<policy name=\"" + name + "\">\n" + body + "\n</policy>";
    }

    /** 해시 입력. 필드 순서가 고정이라 같은 원문이면 같은 값이 된다. */
    String fingerprint() {
        return name + "\u0000" + fields.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining("\u0000"));
    }
}
