package com.example.benefit.domain.document.controller;

import com.example.benefit.global.error.BusinessException;
import com.example.benefit.global.error.FieldErrorDetail;
import java.util.ArrayList;
import java.util.List;

/**
 * 쉼표 구분 정책 ID 쿼리 파라미터(예: {@code policyIds=2051,3107}).
 */
final class PolicyIdsParameter {

    static final int MAX_POLICIES = 50;
    private static final String NAME = "policyIds";

    private PolicyIdsParameter() {
    }

    /** 비어 있으면 null(기본 범위 사용). */
    static List<Long> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        List<Long> ids = new ArrayList<>();
        for (String token : raw.split(",")) {
            String trimmed = token.strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                long id = Long.parseLong(trimmed);
                if (id <= 0) {
                    throw invalidFormat();
                }
                ids.add(id);
            } catch (NumberFormatException e) {
                throw invalidFormat();
            }
        }
        if (ids.size() > MAX_POLICIES) {
            throw BusinessException.invalidField(NAME, FieldErrorDetail.RANGE, "정책은 한 번에 " + MAX_POLICIES + "개까지 볼 수 있어요");
        }
        return ids.isEmpty() ? null : ids;
    }

    private static BusinessException invalidFormat() {
        return BusinessException.invalidField(NAME, FieldErrorDetail.FORMAT, "정책 ID를 쉼표로 구분해 넣어 주세요");
    }
}
