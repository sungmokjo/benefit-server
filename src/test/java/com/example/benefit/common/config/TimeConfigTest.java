package com.example.benefit.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.time.KoreanTime;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class TimeConfigTest {

    @Test
    void 시각은_한국_시간대의_초_단위다() {
        Clock clock = new TimeConfig().clock();

        OffsetDateTime now = OffsetDateTime.now(clock);

        assertThat(clock.getZone()).isEqualTo(KoreanTime.ZONE);
        assertThat(now.getNano()).isZero();
        assertThat(now.getOffset().getTotalSeconds()).isEqualTo(9 * 60 * 60);
    }
}
