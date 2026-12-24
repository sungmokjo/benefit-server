package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import java.util.List;
import org.junit.jupiter.api.Test;

class MemberPolicyJudgeTest {

    private static final EligibilityReason INCOME_UNKNOWN = reason("소득", ConditionType.EXTRA, RuleResult.UNKNOWN,
            "[확인 필요] 소득: 정보가 없어 판단할 수 없어요.");
    private static final EligibilityReason GRADE_FAIL = reason("성적", ConditionType.EXTRA, RuleResult.FAIL,
            "[미충족] 성적: 70점 — 기준 '80점 이상'");
    private static final EligibilityReason AGE_FAIL = reason("나이", ConditionType.CORE, RuleResult.FAIL,
            "[미충족] 나이: 만 30세 — 기준 '만 25세 이하'");

    @Test
    void 대상_아님은_미충족_핵심_조건이_이유다() {
        assertThat(MemberPolicyJudge.changeReason(judgment(MatchStatus.NOT_ELIGIBLE, INCOME_UNKNOWN, GRADE_FAIL, AGE_FAIL)))
                .isEqualTo("[미충족] 나이: 만 30세 — 기준 '만 25세 이하'");
    }

    @Test
    void 일부_조건_미충족은_미충족_조건이고_추가_정보나_공고_확인_필요는_확인_필요_조건이_이유다() {
        assertThat(MemberPolicyJudge.changeReason(judgment(MatchStatus.PARTIAL, INCOME_UNKNOWN, GRADE_FAIL)))
                .isEqualTo("[미충족] 성적: 70점 — 기준 '80점 이상'");
        for (MatchStatus status : List.of(MatchStatus.NEEDS_INFO, MatchStatus.NOTICE_CHECK)) {
            assertThat(MemberPolicyJudge.changeReason(judgment(status, INCOME_UNKNOWN)))
                    .isEqualTo("[확인 필요] 소득: 정보가 없어 판단할 수 없어요.");
        }
    }

    @Test
    void 모집_예정이나_신청_기간_종료는_상태_자체가_이유라_조건_문장을_붙이지_않는다() {
        assertThat(MemberPolicyJudge.changeReason(judgment(MatchStatus.CLOSED, INCOME_UNKNOWN))).isNull();
        assertThat(MemberPolicyJudge.changeReason(judgment(MatchStatus.UPCOMING, INCOME_UNKNOWN))).isNull();
        assertThat(MemberPolicyJudge.changeReason(judgment(MatchStatus.LIKELY))).isNull();
    }

    /** 다른 지역 정책은 회원마다 수천 건이라 지역 조건만 남긴다. */
    @Test
    void 사는_지역이_달라_대상이_아니면_지역_조건만_남긴다() {
        EligibilityReason region = reason("거주 지역", ConditionType.CORE, RuleResult.FAIL, "[미충족] 거주 지역");
        EligibilityReason softRegion = reason("거주 지역", ConditionType.EXTRA, RuleResult.FAIL, "[미충족] 거주 지역");

        Judgment kept = MemberPolicyJudge.kept(judgment(MatchStatus.NOT_ELIGIBLE, INCOME_UNKNOWN, region, AGE_FAIL));
        assertThat(kept.status()).isEqualTo(MatchStatus.NOT_ELIGIBLE);
        assertThat(kept.reasons()).containsExactly(region);
        assertThat(kept.ruleVersion()).isNull();

        Judgment partial = judgment(MatchStatus.PARTIAL, INCOME_UNKNOWN, softRegion);
        assertThat(MemberPolicyJudge.kept(partial)).isEqualTo(partial);
        Judgment tooOld = judgment(MatchStatus.NOT_ELIGIBLE, AGE_FAIL);
        assertThat(MemberPolicyJudge.kept(tooOld)).isEqualTo(tooOld);
    }

    private static Judgment judgment(MatchStatus status, EligibilityReason... reasons) {
        return new Judgment(status, List.of(reasons), List.of(), 1, false);
    }

    private static EligibilityReason reason(String name, ConditionType type, RuleResult result, String sentence) {
        return new EligibilityReason(name, type, result, result == RuleResult.UNKNOWN ? UnknownReason.U1_NO_USER_VALUE : null,
                null, null, sentence, null, null);
    }
}
