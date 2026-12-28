package com.example.benefit.domain.comparison.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 문장은 수집한 공고에 실제로 나오는 모양을 줄여 쓴 것이다. */
class DuplicateLimitSentencesTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "타 이용권 중복수혜 불가(일반평생교육이용권·기타 지자체 이용권)",
            "학자금대출/타 기관장학금/교내장학금 등 등록금 항목 중복수혜 불가",
            "타 장학금 중복 불가",
            "산후조리비 지원사업과 중복지원 안됨",
            "주택수리비 지원사업과 중복 지원 제외",
            "다른 할인과 중복 적용되지 않으며, 일부 프로그램은 감면에서 제외될 수 있습니다.",
            "정부 및 지자체 유사사업 중복참여자",
            "향토 장학금 성적 우수 장학금 복지 장학금 간 중복 신청 불가",
            "본 장학재단 내 중복 신청 불가",
            "지역 장학금 다자녀 분야와 중복 불가",
            "정부 및 지자체에서 시행 중인 유사사업 참여자는 중복 가입 불가",
            "타 장학금 400만원 이상 또는 등록금 전액 수혜자 지원 불가",
            "타 장학금 수혜자 제외",
            "다른 법령에 따라 지원금을 받은 경우 제외",
            "다른 장학재단에서 장학금을 받고 있는 자 제외 (국가 장학금은 중복 수혜 가능)",
            "국가 및 교내 장학금 외 타 외부 장학금과 중복 수혜 불가능",
            "중복지원 불가",
            "중복지급 제외: 에너지바우처 수급자, 한부모가족복지시설 입소자",
            "감면 사유가 중복되는 경우 감면율이 가장 큰 사유 하나만 적용한다."})
    void 다른_지원과의_중복을_제한하는_문장을_찾는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ 재학생\n○ " + sentence + "\n○ 문의처는 홈페이지 참고")).containsExactly(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "타 장학금과 중복수혜 가능",
            "타 장학금과 중복수혜 가능(장학기관 방침에 의해 취소 및 반납이 있을 수 있음)",
            "타 기관 장학금 등 중복 지원 가능(본인이 수령하는 장학금을 제외한 학비만 지원)",
            "반값등록금과 중복 지원(단독 신청 불가)",
            "중복지원제외 : 해당없음",
            "중복수혜 제한 없음",
            "타 보험과 상관없이 중복 보장함으로써 예기치 않은 피해를 지원",
            "이중언어를 쓰지 않는 학생도 신청 가능",
            "해외 영주권자 및 이중국적자 제외"})
    void 함께_받을_수_있다는_문장과_중복_수혜_이야기가_아닌_문장은_찾지_않는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1인당 1회만 지급, 과거에 지원받은 대상자는 중복지원 불가",
            "7년 이내에 중복 수혜 이력이 없는 자",
            "분야별 중복신청 불가",
            "동일한 수상실적으로 중복 수혜 불가",
            "2개 이상의 시설에 겸직의 경우 중복지급 불가"})
    void 같은_지원을_두_번_받지_못한다는_문장은_찾지_않는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "타 시군으로 주소지를 옮기면 지원금 지급 제외",
            "타시도에서 전입하는 학생으로 교복 지원을 한 번도 받지 않은 학생"})
    void 이사나_전학_조건은_찾지_않는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).isEmpty();
    }

    @Test
    void 제한_대상_칸에_이름만_적힌_다른_지원_수혜자도_찾는다() {
        assertThat(DuplicateLimitSentences.find("[성적 기준]\n해당없음\n\n[자격 제한]\n○ 휴학생○ 타 기관 장학금 수혜자\n\n[추천 필요 여부]\n해당없음"))
                .containsExactly("타 기관 장학금 수혜자");
        assertThat(DuplicateLimitSentences.find("[참여 제한 대상]\n- 다른 기관 및 지자체의 유사한 사업으로 지원을 받고 있는 경우"))
                .containsExactly("다른 기관 및 지자체의 유사한 사업으로 지원을 받고 있는 경우");
        assertThat(DuplicateLimitSentences.find("[특정 자격]\n○ 타 기관 장학금 수혜자")).isEmpty();
    }

    @Test
    void 줄바꿈_없이_기호로_이어_쓴_공고에서도_그_문장만_꺼낸다() {
        assertThat(DuplicateLimitSentences.find("○ 1인당 200만원○ 국가장학금과 중복수혜 가능○ 타 외부 장학금과 중복 수혜 불가능※ 자세한 사항은 홈페이지 참고"))
                .containsExactly("타 외부 장학금과 중복 수혜 불가능");
        assertThat(DuplicateLimitSentences.find("(단, 국가장학금 중복수혜 불가)")).containsExactly("(단, 국가장학금 중복수혜 불가)");
    }

    @Test
    void 무엇과의_중복인지_적힌_문장을_먼저_고르고_두_문장까지_준다() {
        assertThat(DuplicateLimitSentences.find("중복지원 불가\n- 국가장학금과 중복수혜 불가", "- 타 시도 이용권과 중복수혜 불가\n- 다른 사업과 중복지원 불가"))
                .containsExactly("국가장학금과 중복수혜 불가", "타 시도 이용권과 중복수혜 불가");
        assertThat(DuplicateLimitSentences.find("중복지원 불가\n중복수혜 금지")).containsExactly("중복지원 불가");
    }

    @Test
    void 띄어쓰기와_기호만_다른_같은_문장은_한_번만_준다() {
        assertThat(DuplicateLimitSentences.find("○ 타 장학금과 중복 수혜 불가", "※ 타 장학금과 중복수혜 불가."))
                .containsExactly("타 장학금과 중복 수혜 불가");
    }

    @Test
    void 긴_문단은_제한을_적은_부분만_잘라_준다() {
        String before = "지원 대상은 관내에 주민등록을 두고 실제 거주하는 청년이며 ".repeat(6);
        String after = " 자세한 서류와 신청 방법은 공고문을 확인해 주시기 바랍니다".repeat(6);

        assertThat(DuplicateLimitSentences.find(before + "국가장학금과 중복수혜 불가" + after)).singleElement().asString()
                .contains("국가장학금과 중복수혜 불가").startsWith("…").endsWith("…").hasSizeLessThanOrEqualTo(130);
    }

    @Test
    void 원문이_없으면_빈_목록이다() {
        assertThat(DuplicateLimitSentences.find(null, "", "  ")).isEmpty();
    }
}
