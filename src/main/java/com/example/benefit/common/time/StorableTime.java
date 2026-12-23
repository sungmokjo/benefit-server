package com.example.benefit.common.time;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.FieldErrorReason;
import java.time.OffsetDateTime;

/**
 * 운영자가 넣은 시각을 DB에 담을 수 있는지 확인한다. 공지·배너의 시각 열은 MySQL TIMESTAMP라 2038-01-19까지만 담을 수 있어,
 * "끝없음"으로 흔히 쓰는 2099-12-31을 그대로 저장하면 500이 된다.
 */
public final class StorableTime {

    private static final OffsetDateTime FROM = OffsetDateTime.parse("1971-01-01T00:00:00+09:00");
    private static final OffsetDateTime UNTIL = OffsetDateTime.parse("2038-01-01T00:00:00+09:00");

    private StorableTime() {
    }

    /** 1971~2037년(한국 시간) 밖이면 400. null은 넘긴다. */
    public static void check(String field, OffsetDateTime time) {
        if (time != null && (time.isBefore(FROM) || !time.isBefore(UNTIL))) {
            throw ApiException.invalidField(field, FieldErrorReason.RANGE, "1971년부터 2037년까지의 시각만 넣을 수 있어요");
        }
    }
}
