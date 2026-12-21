package com.example.benefit.common.time;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * 한국 시간 기준 시각·날짜 (명세 1장: 일시는 +09:00, 초 단위).
 */
public final class KstTime {

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private KstTime() {
    }

    /** 응답용: +09:00으로 바꾸고 초 단위로 자른다. null이면 null. */
    public static OffsetDateTime of(OffsetDateTime time) {
        return time == null ? null
                : time.atZoneSameInstant(ZONE).toOffsetDateTime().truncatedTo(ChronoUnit.SECONDS);
    }

    public static OffsetDateTime now() {
        return OffsetDateTime.now(ZONE);
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }
}
