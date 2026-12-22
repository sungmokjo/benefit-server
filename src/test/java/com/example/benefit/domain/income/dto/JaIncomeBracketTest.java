package com.example.benefit.domain.income.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class JaIncomeBracketTest {

    private static final long MEDIAN = 1_000_000;

    @Test
    void 경계값은_아래_구간에_포함된다() {
        assertThat(JaIncomeBracket.of(0, MEDIAN)).isEqualTo(JaIncomeBracket.UNDER_50);
        assertThat(JaIncomeBracket.of(500_000, MEDIAN)).isEqualTo(JaIncomeBracket.UNDER_50);
        assertThat(JaIncomeBracket.of(750_000, MEDIAN)).isEqualTo(JaIncomeBracket.FROM_51_TO_75);
        assertThat(JaIncomeBracket.of(1_000_000, MEDIAN)).isEqualTo(JaIncomeBracket.FROM_76_TO_100);
        assertThat(JaIncomeBracket.of(2_000_000, MEDIAN)).isEqualTo(JaIncomeBracket.FROM_101_TO_200);
    }

    @Test
    void 경계를_1원이라도_넘으면_다음_구간이다() {
        assertThat(JaIncomeBracket.of(500_001, MEDIAN)).isEqualTo(JaIncomeBracket.FROM_51_TO_75);
        assertThat(JaIncomeBracket.of(2_000_001, MEDIAN)).isEqualTo(JaIncomeBracket.OVER_200);
    }

    @Test
    void 반올림한_비율이_50_0이어도_실제로_50퍼센트를_넘으면_다음_구간이다() {
        // 4인 2026년 기준 6,494,738원의 50%는 3,247,369원. 1원 많으면 비율은 50.0%로 보이지만 50% 초과다.
        assertThat(JaIncomeBracket.of(3_247_369, 6_494_738)).isEqualTo(JaIncomeBracket.UNDER_50);
        assertThat(JaIncomeBracket.of(3_247_370, 6_494_738)).isEqualTo(JaIncomeBracket.FROM_51_TO_75);
    }
}
