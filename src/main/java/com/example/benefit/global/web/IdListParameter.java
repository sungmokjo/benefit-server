package com.example.benefit.global.web;

import com.example.benefit.global.error.BusinessException;
import com.example.benefit.global.error.FieldErrorDetail;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 쉼표 구분 ID 쿼리 파라미터(예: {@code policyIds=2051,3107}). 중복은 한 번만 남기고 순서는 지킨다.
 */
public final class IdListParameter {

    private IdListParameter() {
    }

    /** 비어 있으면 빈 목록. 숫자가 아니거나 0 이하면 400 FORMAT, max개를 넘으면 400 RANGE. */
    public static List<Long> parse(String raw, String name, int max) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (String token : raw.split(",")) {
            String trimmed = token.strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                long id = Long.parseLong(trimmed);
                if (id <= 0) {
                    throw invalidFormat(name);
                }
                ids.add(id);
            } catch (NumberFormatException e) {
                throw invalidFormat(name);
            }
        }
        if (ids.size() > max) {
            throw BusinessException.invalidField(name, FieldErrorDetail.RANGE, "한 번에 " + max + "개까지 넣을 수 있어요");
        }
        return new ArrayList<>(ids);
    }

    private static BusinessException invalidFormat(String name) {
        return BusinessException.invalidField(name, FieldErrorDetail.FORMAT, "ID를 쉼표로 구분해 넣어 주세요");
    }
}
