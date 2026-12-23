package com.example.benefit.common.time;

import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 신청 마감 시각 보정. 원천에 시각 없이 날짜만 온 마감(자정 00:00:00)은 그날 끝(23:59:59)으로 본다.
 * 마감일은 그날 하루 종일 유효하다고 보는 게 자연스럽고, 자정으로 두면 그날 아침부터 마감 처리돼 버린다.
 * 응답의 {@code applyPeriod.end} 표시에 쓴다(DAT-01 적재가 생기면 적재 단계로 옮길 수 있다).
 */
public final class ApplyEnd {

    private ApplyEnd() {
    }

    /** 자정(시각 없음)이면 같은 날 23:59:59로, 그 밖에는 그대로. null은 null. */
    public static LocalDateTime effective(LocalDateTime applyEndAt) {
        if (applyEndAt == null) {
            return null;
        }
        return applyEndAt.toLocalTime().equals(LocalTime.MIDNIGHT)
                ? applyEndAt.toLocalDate().atTime(23, 59, 59)
                : applyEndAt;
    }
}
