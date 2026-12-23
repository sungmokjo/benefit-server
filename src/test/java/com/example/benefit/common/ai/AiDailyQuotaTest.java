package com.example.benefit.common.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class AiDailyQuotaTest {

    private final Clock clock = mock(Clock.class);
    private final AiDailyQuota quota = new AiDailyQuota(clock);

    @Test
    void 대상마다_따로_세고_날이_바뀌면_다시_센다() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        given(clock.instant()).willReturn(Instant.parse("2026-12-17T14:59:00Z"));

        assertThat(quota.tryUse("example:1", 2)).isTrue();
        assertThat(quota.tryUse("example:1", 2)).isTrue();
        assertThat(quota.tryUse("example:1", 2)).isFalse();
        assertThat(quota.tryUse("example:2", 2)).isTrue();

        // 한국 시간으로 자정이 지났다
        given(clock.instant()).willReturn(Instant.parse("2026-12-17T15:01:00Z"));
        assertThat(quota.tryUse("example:1", 2)).isTrue();
    }
}
