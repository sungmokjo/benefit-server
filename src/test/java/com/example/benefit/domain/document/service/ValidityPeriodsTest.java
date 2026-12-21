package com.example.benefit.domain.document.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ValidityPeriodsTest {

    @Test
    void 문구에서_기간을_읽는다() {
        assertThat(ValidityPeriods.toDays("최근 3개월")).hasValue(90);
        assertThat(ValidityPeriods.toDays("발급일로부터 30일 이내")).hasValue(30);
        assertThat(ValidityPeriods.toDays("2주 이내 발급")).hasValue(14);
        assertThat(ValidityPeriods.toDays("1년 이내")).hasValue(365);
        assertThat(ValidityPeriods.toDays("신청일 기준 최근 발급분")).isEmpty();
        assertThat(ValidityPeriods.toDays(null)).isEmpty();
    }

    @Test
    void 문구가_같거나_모두_없으면_경고하지_않는다() {
        assertThat(ValidityPeriods.differenceWarning(List.of("최근 3개월", "최근 3개월"))).isEmpty();
        assertThat(ValidityPeriods.differenceWarning(Arrays.asList(null, null))).isEmpty();
        assertThat(ValidityPeriods.differenceWarning(List.of("최근 3개월"))).isEmpty();
    }

    @Test
    void 문구가_다르면_가장_짧은_기준을_알려준다() {
        assertThat(ValidityPeriods.differenceWarning(List.of("최근 3개월 이내", "발급일로부터 30일 이내", "1년 이내")))
                .hasValue("정책마다 발급 유효기간이 달라요. 가장 짧은 기준(발급일로부터 30일 이내)에 맞춰 준비하세요.");
        assertThat(ValidityPeriods.differenceWarning(Arrays.asList(null, "최근 1개월 이내 발급")))
                .hasValue("정책마다 발급 유효기간이 달라요. 가장 짧은 기준(최근 1개월 이내 발급)에 맞춰 준비하세요.");
    }

    @Test
    void 기간을_읽을_수_없으면_정책별로_확인하라고_한다() {
        assertThat(ValidityPeriods.differenceWarning(Arrays.asList(null, "최근 발급분")))
                .hasValue("정책마다 발급 유효기간이 달라요. 정책별 기준을 확인하고 준비하세요.");
    }
}
