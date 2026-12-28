package com.example.benefit.domain.applicationguide.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.service.EligibilityEngine;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class NextActionTextTest {

    @Test
    void 날짜는_시각이_있으면_시까지_자정이나_하루_끝이면_날짜만_쓴다() {
        assertThat(NextActionText.until(LocalDateTime.of(2027, 1, 7, 18, 0))).isEqualTo("1월 7일(목) 18시까지");
        assertThat(NextActionText.until(LocalDateTime.of(2027, 1, 7, 9, 30))).isEqualTo("1월 7일(목) 9시 30분까지");
        assertThat(NextActionText.until(LocalDateTime.of(2027, 1, 7, 23, 59))).isEqualTo("1월 7일(목)까지");
        assertThat(NextActionText.from(LocalDateTime.of(2027, 1, 4, 0, 0))).isEqualTo("1월 4일(월)부터");
    }

    @Test
    void 확인할_조건은_신청_기간을_빼고_세고_중복_수혜는_여부로_부른다() {
        assertThat(NextActionText.byStatus(needsInfo("학자금 지원구간", EligibilityEngine.PERIOD_CONDITION)))
                .isEqualTo("학자금 지원구간만 확인되면 신청할 수 있어요");
        assertThat(NextActionText.byStatus(needsInfo(EligibilityEngine.PERIOD_CONDITION)))
                .isEqualTo("신청 기간은 공고에서 확인해 주세요");
        assertThat(NextActionText.byStatus(needsInfo("소득", EligibilityEngine.DUPLICATE_CONDITION)))
                .isEqualTo("소득 등 2개 조건을 확인하면 신청할 수 있어요");
        assertThat(NextActionText.byStatus(unknown(MatchStatus.DUPLICATE_CHECK, EligibilityEngine.DUPLICATE_CONDITION)))
                .isEqualTo("중복 수혜 여부만 확인되면 신청할 수 있어요");
        assertThat(NextActionText.byStatus(unknown(MatchStatus.DUPLICATE_CHECK, EligibilityEngine.DUPLICATE_CONDITION, "성적 기준")))
                .isEqualTo("중복 수혜 여부 등 2개 조건을 확인하면 신청할 수 있어요");
        assertThat(NextActionText.byStatus(needsInfo("나이", "소득", "나이")))
                .isEqualTo("나이 등 2개 조건을 확인하면 신청할 수 있어요");
    }

    @Test
    void 상태별_요약() {
        assertThat(NextActionText.byStatus(judgment(MatchStatus.LIKELY)))
                .isEqualTo("조건을 모두 충족해요. 마감 전에 신청하세요");
        assertThat(NextActionText.byStatus(judgment(MatchStatus.CLOSED))).isEqualTo("이번 신청 기간은 끝났어요");
        assertThat(NextActionText.byStatus(judgment(MatchStatus.UPCOMING))).isEqualTo("모집이 시작되면 신청할 수 있어요");
        assertThat(NextActionText.byStatus(judgment(MatchStatus.NOTICE_CHECK))).isEqualTo("신청 기간은 공고에서 확인해 주세요");
    }

    private static Judgment needsInfo(String... unknownConditions) {
        return unknown(MatchStatus.NEEDS_INFO, unknownConditions);
    }

    private static Judgment unknown(MatchStatus status, String... unknownConditions) {
        List<EligibilityReason> reasons = Arrays.stream(unknownConditions)
                .map(name -> new EligibilityReason(name, ConditionType.CORE, RuleResult.UNKNOWN, null, null, null, null,
                        null, null, null))
                .toList();
        return new Judgment(status, reasons, 1, false);
    }

    private static Judgment judgment(MatchStatus status) {
        return new Judgment(status, List.of(), 1, false);
    }
}
