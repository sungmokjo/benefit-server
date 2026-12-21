package com.example.benefit.domain.auth.support;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;

/** 응답 일시는 +09:00, 초 단위로 맞춘다 (명세 1장). */
public final class KstTime {

    private KstTime() {
    }

    public static OffsetDateTime of(Instant instant) {
        return instant == null ? null
                : instant.atZone(SignupRules.KST).toOffsetDateTime().truncatedTo(ChronoUnit.SECONDS);
    }
}
