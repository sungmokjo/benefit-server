package com.example.benefit.domain.aiexplanation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.benefit.domain.policy.entity.Policy;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PolicySourceTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 12, 30, 23, 59, 59);

    private final Policy policy = mock(Policy.class);

    @Test
    void 신청_기간_글이_없으면_날짜로_채운다() {
        assertThat(applyPeriod(START, END, false)).isEqualTo("2026.1.1 ~ 2026.12.30");
        assertThat(applyPeriod(null, END, false)).isEqualTo("~ 2026.12.30");
        assertThat(applyPeriod(START, null, false)).isEqualTo("2026.1.1 ~");
        assertThat(applyPeriod(null, null, true)).isEqualTo("상시 신청");
        assertThat(applyPeriod(null, null, false)).as("기간을 모르면 넣지 않는다").isNull();
    }

    @Test
    void 신청_기간_글이_있으면_그_글을_쓴다() {
        given(policy.sourceTexts()).willReturn(new LinkedHashMap<>(Map.of("applyPeriod", "매월 1일부터 10일까지")));
        given(policy.getApplyEndAt()).willReturn(END);

        assertThat(PolicySource.of(policy, null).fields()).containsEntry("applyPeriod", "매월 1일부터 10일까지");
    }

    @Test
    void 신청_기간과_방법만_있고_내용이_짧으면_풀어_쓸_것이_없다고_본다() {
        given(policy.sourceTexts()).willReturn(new LinkedHashMap<>(Map.of("target", "청년")));

        assertThat(PolicySource.of(policy, "주민센터 방문 ".repeat(20)).tooShort()).isTrue();
    }

    @Test
    void 정책_이름에_적힌_숫자도_원문으로_보고_신청_방법이_바뀌면_다른_원문으로_본다() {
        given(policy.getName()).willReturn("2027년 청년 월세 지원");
        given(policy.sourceTexts()).willReturn(new LinkedHashMap<>(Map.of("target", "무주택 청년")));

        PolicySource source = PolicySource.of(policy, "방문 신청");

        assertThat(source.texts()).contains("2027년 청년 월세 지원", "무주택 청년", "방문 신청");
        assertThat(source.fingerprint()).isNotEqualTo(PolicySource.of(policy, "온라인 신청").fingerprint());
    }

    private String applyPeriod(LocalDateTime start, LocalDateTime end, boolean alwaysOpen) {
        given(policy.sourceTexts()).willReturn(new LinkedHashMap<>());
        given(policy.getApplyStartAt()).willReturn(start);
        given(policy.getApplyEndAt()).willReturn(end);
        given(policy.isApplyAlwaysOpen()).willReturn(alwaysOpen);
        return PolicySource.of(policy, " ").fields().get("applyPeriod");
    }
}
