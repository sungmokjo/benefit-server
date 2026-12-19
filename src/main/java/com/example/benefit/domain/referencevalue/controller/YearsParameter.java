package com.example.benefit.domain.referencevalue.controller;

import com.example.benefit.global.error.BusinessException;
import com.example.benefit.global.error.FieldErrorDetail;
import java.util.ArrayList;
import java.util.List;

/**
 * 쉼표 구분 연도 쿼리 파라미터(예: {@code years=2026,2027}).
 */
final class YearsParameter {

    private static final int MAX_YEARS = 10;
    private static final String NAME = "years";

    private YearsParameter() {
    }

    /** 비어 있으면 null(기본 범위 사용). */
    static List<Integer> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        List<Integer> years = new ArrayList<>();
        for (String token : raw.split(",")) {
            String trimmed = token.strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (!trimmed.matches("\\d{4}")) {
                throw BusinessException.invalidField(NAME, FieldErrorDetail.FORMAT, "연도를 쉼표로 구분해 넣어 주세요(예: 2026,2027)");
            }
            years.add(Integer.parseInt(trimmed));
        }
        if (years.size() > MAX_YEARS) {
            throw BusinessException.invalidField(NAME, FieldErrorDetail.RANGE, "연도는 한 번에 " + MAX_YEARS + "개까지 볼 수 있어요");
        }
        return years.isEmpty() ? null : years;
    }
}
