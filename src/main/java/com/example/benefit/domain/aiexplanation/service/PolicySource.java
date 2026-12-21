package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.domain.policy.entity.Policy;
import java.util.Map;
import java.util.stream.Collectors;

/** AI에 보내는 정책 원문 묶음. 원문은 지시가 아니라 데이터임을 태그로 구분한다. */
record PolicySource(String name, Map<String, String> fields) {

    /** 이보다 짧으면 풀어 쓸 내용이 없다고 본다. */
    static final int MIN_SOURCE_LENGTH = 50;

    static PolicySource of(Policy policy) {
        return new PolicySource(policy.getName(), policy.sourceTexts());
    }

    boolean tooShort() {
        return fields.values().stream().mapToInt(String::length).sum() < MIN_SOURCE_LENGTH;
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
