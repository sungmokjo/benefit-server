package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator.Evaluation;
import org.junit.jupiter.api.Test;

class ResidenceConditionTest {

    @Test
    void 전국_정책이면_거주_지역_조건이_없다() {
        assertThat(ResidenceCondition.evaluate(null, "11440")).isEmpty();
        assertThat(ResidenceCondition.evaluate(" ", "11440")).isEmpty();
    }

    @Test
    void 시도가_다르면_미충족이고_시도_전역_정책은_그_시도면_충족이다() {
        assertThat(result("41", "11440")).isEqualTo(RuleResult.FAIL);
        assertThat(result("11440", "26110")).isEqualTo(RuleResult.FAIL);
        assertThat(result("11", "11440")).isEqualTo(RuleResult.PASS);
        assertThat(result("11", "11")).isEqualTo(RuleResult.PASS);
    }

    @Test
    void 시군구_정책은_그_시군구와_그_안의_일반구만_충족이다() {
        assertThat(result("11440", "11440")).isEqualTo(RuleResult.PASS);
        assertThat(result("11440", "11680")).isEqualTo(RuleResult.FAIL);
        assertThat(result("41110", "41111")).isEqualTo(RuleResult.PASS); // 수원시 정책, 장안구 주민
        assertThat(result("41110", "41130")).isEqualTo(RuleResult.FAIL); // 수원시 정책, 성남시 주민
    }

    @Test
    void 거주지를_안_넣었거나_시도나_시까지만_넣어_가를_수_없으면_거주지를_묻는다() {
        Evaluation none = ResidenceCondition.evaluate("41", null).orElseThrow();
        assertThat(none.result()).isEqualTo(RuleResult.UNKNOWN);
        assertThat(none.unknownReason()).isEqualTo(UnknownReason.U1_NO_USER_VALUE);
        assertThat(none.myValueSummary()).isEqualTo("입력 안 함");
        assertThat(none.missingField()).isEqualTo("sigunguCode");

        Evaluation sidoOnly = ResidenceCondition.evaluate("11440", "11").orElseThrow();
        assertThat(sidoOnly.result()).isEqualTo(RuleResult.UNKNOWN);
        assertThat(sidoOnly.missingField()).isEqualTo("sigunguCode");
        assertThat(sidoOnly.explanation())
                .isEqualTo("서울특별시 마포구만 대상이에요. 사는 시·군·구를 자세히 입력하면 다시 확인해요.");
        assertThat(result("41111", "41110")).isEqualTo(RuleResult.UNKNOWN); // 장안구 정책, 수원시까지만 입력
    }

    @Test
    void 옛_강원_전북_코드와_세종시_코드도_같은_지역으로_본다() {
        assertThat(result("51", "42")).isEqualTo(RuleResult.PASS); // 지역 목록(API-014)의 옛 강원 코드
        assertThat(result("51", "11")).isEqualTo(RuleResult.FAIL);
        assertThat(result("52110", "45")).isEqualTo(RuleResult.UNKNOWN); // 옛 전북 시도 코드로는 시군구를 못 가른다
        assertThat(result("36110", "36")).isEqualTo(RuleResult.PASS); // 세종은 시군구가 하나
    }

    @Test
    void 전남광주통합특별시는_새_코드와_옛_광주_전남_코드를_같은_지역으로_본다() {
        assertThat(result("12", "29")).isEqualTo(RuleResult.PASS); // 지역 목록(API-014)의 옛 광주 코드
        assertThat(result("12", "46")).isEqualTo(RuleResult.PASS);
        assertThat(result("12", "12300")).isEqualTo(RuleResult.PASS);
        assertThat(result("12300", "29170")).isEqualTo(RuleResult.PASS); // 북구
        assertThat(result("29170", "12300")).isEqualTo(RuleResult.PASS);
        assertThat(result("12300", "46230")).isEqualTo(RuleResult.FAIL); // 북구 정책, 광양시 주민
        assertThat(result("12300", "29")).isEqualTo(RuleResult.UNKNOWN); // 시도까지만 입력
        assertThat(result("12", "11440")).isEqualTo(RuleResult.FAIL);
        assertThat(result("11", "12300")).isEqualTo(RuleResult.FAIL);
    }

    @Test
    void 대상_지역이_여럿이면_그중_한_곳에_살면_충족이고_모두_아니면_미충족이다() {
        String gwangju = "12210,12240,12270,12300,12330";
        assertThat(result(gwangju, "12300")).isEqualTo(RuleResult.PASS);
        assertThat(result(gwangju, "29170")).isEqualTo(RuleResult.PASS); // 옛 광주 북구 코드
        assertThat(result(gwangju, "12110")).isEqualTo(RuleResult.FAIL); // 목포시
        assertThat(result(gwangju, "12")).isEqualTo(RuleResult.UNKNOWN); // 시도까지만 입력
        assertThat(result("11440,50", "50110")).isEqualTo(RuleResult.PASS); // 마포구와 제주
        assertThat(result("11440,50", "11680")).isEqualTo(RuleResult.FAIL);
        assertThat(result("11440,50", "41110")).isEqualTo(RuleResult.FAIL);
    }

    @Test
    void 코드가_비슷한_다른_군은_같은_시의_구로_보지_않는다() {
        assertThat(result("43740", "43745")).isEqualTo(RuleResult.FAIL); // 영동군 정책, 증평군 주민
        assertThat(result("41590", "41597")).isEqualTo(RuleResult.PASS); // 화성시 정책, 동탄구 주민
    }

    @Test
    void 대상_지역은_이름으로_보여_주고_다섯_곳이_넘으면_줄인다() {
        assertThat(ResidenceCondition.area("11440")).isEqualTo("서울특별시 마포구");
        assertThat(ResidenceCondition.area("12210,12240,50")).isEqualTo("전남광주통합특별시 동구·서구, 제주특별자치도");
        assertThat(ResidenceCondition.area("12110,12130,12150,12170,12190,12710"))
                .isEqualTo("전남광주통합특별시 목포시·여수시·순천시 등 6곳");
        assertThat(ResidenceCondition.area("41999")).isEqualTo("경기도 일부 지역(41999)"); // 코드표에 없는 새 코드
    }

    @Test
    void 내_거주지는_시도와_시군구_이름으로_보여_준다() {
        assertThat(ResidenceCondition.evaluate("41", "11440").orElseThrow().myValueSummary()).isEqualTo("서울특별시 마포구");
        assertThat(ResidenceCondition.evaluate("51", "42").orElseThrow().myValueSummary()).isEqualTo("강원특별자치도");
    }

    private static RuleResult result(String policyRegion, String memberRegion) {
        return ResidenceCondition.evaluate(policyRegion, memberRegion).orElseThrow().result();
    }
}
