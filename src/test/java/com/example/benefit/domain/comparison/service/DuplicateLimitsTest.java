package com.example.benefit.domain.comparison.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.comparison.service.DuplicateLimits.Found;
import com.example.benefit.domain.comparison.service.DuplicateLimits.Notice;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 공고 문장과 정책 이름은 수집한 공고에 실제로 나오는 모양을 줄여 쓴 것이다. */
class DuplicateLimitsTest {

    private static final String NO_LIMIT = "○ 관내에 사는 사람";

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // 지원의 종류를 적은 문장
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | 타 장학금 중복 불가",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 우수대학 진학생(재단법인 한빛장학회) | 직전학기 등록금 전액을 지원받은 대학생 제외",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | 국가장학금을 받은 자는 지원 불가",
            "학자금대출 이자지원 | 희망장학금 | 학자금대출/타 기관장학금/교내장학금 등 등록금 항목 중복수혜 불가",
            "청년월세 한시 특별지원 | 부산 청년 월세 지원 | 국토부 청년월세 등 유사한 주거지원을 받고 있는 자 제외",
            "산모·신생아 건강관리 지원사업 | 다자녀 가정 지원 | 산후조리비 지원사업과 중복지원 안됨",
            // 이름을 바로 적은 문장
            "기초연금 | 장수수당 | 85세 이상 노인(단, 기초연금 수급자 제외)",
            "주거급여(맞춤형 급여) | 청년 월세 지원 | 주거급여 수급자 제외",
            "구직급여 | 청년애꿈수당 | 국민취업지원제도, 실업급여, 기타 구직활동 수당 등 유사사업에 참여 중인 자 제외",
            "에너지바우처 | 저소득 한부모 월동비 지원 | 에너지 바우처 지원대상자는 제외",
            "성인심리지원서비스 | 임산부생활건강지원서비스 | 성인심리지원서비스 제공받는 중이면 신청불가",
            "희망장학금 | 대학생 생활비 지원 | 타 기관 장학금 수혜자 제외",
            "참전유공자 명예수당 | 보훈예우수당 | 타 법령에 따른 보훈수당을 받는 자 제외",
            "첫만남이용권 지원 | 출산장려금 지원 | 타 지자체 출산지원금 수혜자 제외",
            "첫만남이용권 지원 | 산후조리비 지원 | 첫만남이용권과 중복지원 불가",
            "긴급복지 해산급여 | 산후조리원 이용료 감면 | 해산급여 및 산모신생아 건강관리지원사업과 중복 지원 안됨",
            "부모급여(영아수당) 지원 | 아이돌봄서비스 | 자녀양육 정부지원 중복 금지 기준",
            "가정양육수당 지원 | 어린이집 이용 지원 | 가정양육수당 수급자 제외",
            // 무엇과의 중복인지 적지 않은 문장은 같은 종류의 지원에만
            "청년월세 한시 특별지원 | 광주 청년 월세 지원 | 중복지원 불가",
            "국민내일배움카드 창업 과정(예비창업패키지) | 청년 창업 지원사업 | 정부 및 지자체 유사사업 중복참여자 제외"})
    void 한쪽_공고의_제한_문장이_다른_쪽을_가리키면_찾는다(String tracked, String policy, String sentence) {
        assertThat(found(notice(1, tracked, NO_LIMIT), notice(2, policy, "○ " + sentence)))
                .contains(new Found(tracked, false, sentence, "https://example.com/2"));
        // 받고 있는 정책의 공고에 적혀 있어도 같다
        assertThat(found(notice(1, policy, "○ " + sentence), notice(2, tracked, NO_LIMIT)))
                .contains(new Found(policy, true, sentence, "https://example.com/1"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // 관계없는 종류의 지원
            "K-패스 | 희망장학금 | 타 장학금 중복 불가",
            "K-패스 | 청년 월세 지원 | 중복지원 불가",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 청년 월세 지원 | 정부 및 지자체 유사사업 참여자는 중복 가입 불가",
            // 다른 지원의 이름만 적은 문장
            "성적우수장학금 | 주민자녀 장학금 | 통장자녀장학금을 지원 받은 학생 제외",
            "다자녀 장학금 | 희망장학금 | 국가장학금과 중복수혜 불가",
            "장애인활동지원 | 가사지원 서비스 | 노인맞춤돌봄서비스 대상자 제외",
            "첫만남이용권 지원 | 긴급복지 해산비지원 | 긴급지원 해산비는 기초생활보장 해산급여와 중복 지원이 불가합니다",
            "첫만남이용권 지원 | 장애인가정 출산지원금 지원 | 보건복지부의 여성장애인 출산비용 지원사업의 중복 지원 불가",
            "첫만남이용권 지원 | 산후조리원 이용료 감면 | 해산급여 및 산모신생아 건강관리지원사업과 중복 지원 안됨",
            "부모급여(영아수당) 지원 | 지역사회서비스 청년사업단 | 아이돌봄 대상자는 중복제한",
            "참전유공자 유족위로금 지원 | 가사지원서비스 | 제외대상 : 장애인활동지원 서비스, 노인장기요양보험, 국가보훈처 보훈재가복지서비스 등 유사서비스 이용자",
            "참전유공자 사망위로금 지원 | 보훈장학금 | 당해연도 타 장학금을 받은 자 제외",
            "참전유공자 사망위로금 지원 | 국가유공자 주차요금 감면 | 다른 감면사유와 중복 적용되지 않음",
            "희망장학금 | 대학생 해외연수 지원 | 정부지원 사업 참여자와 등록금, 장학 혜택을 받는 자 제외",
            "저소득 난방비 지원 | 한부모가족 연료비 지원 | 에너지바우처와 중복지원 불가",
            "K-패스 | 희망장학금(평택시) | 평택시 외 타 기관 장학금 중복 불가",
            "K-패스 | 교통약자 이동지원 | 복지콜과 장애인콜택시 중복 이용 불가",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 대학생 학자금 이자지원 | 중복지원 불가",
            "청년월세 한시 특별지원 | 청년 창업공간 지원사업 | 타 기관에서 창업공간지원(임차료 등)을 받고 있는 경우 제외",
            // 받는 사람이어야 한다는 조건
            "기초연금 | 노인맞춤돌봄 안부살피기 | 65세 이상 기초연금수급자로 유사중복사업 자격에 해당되지 않은 자",
            "기초연금 | 병원동행 서비스 | 65세 이상 기초 연금대상자 (단, 유사 복지 서비스 이용자는 제외)",
            "기초연금 | 독거노인 생활용품 지원 | 기초연금 수급자로서 유사중복사업 자격에 해당되지 않는 자",
            // 함께 받을 수 있다고 적은 지원
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | 다른 장학재단에서 장학금을 받고 있는 자 제외 (국가 장학금은 중복 수혜 가능)",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | 타 교외 장학재단 장학금 수혜자 지원불가 (국가장학금 제외)",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | 국가장학금과 교내장학금을 제외한 타 장학금 비수혜자",
            "청년내일저축계좌 | 우수인재 고용촉진 지원 | 유사 중복사업 가입 기업 제외, 단 청년내일채움공제 사업과는 중복 허용",
            // 한 기관 안의 이야기
            "성적우수장학금 | 희망장학금 | 본 장학재단 내 중복 신청 불가"})
    void 다른_쪽과_관계없는_문장이면_찾지_않는다(String tracked, String policy, String sentence) {
        assertThat(found(notice(1, tracked, NO_LIMIT), notice(2, policy, "○ " + sentence))).isEmpty();
    }

    @Test
    void 한_기관_안의_중복_제한은_그_기관의_지원끼리만_본다() {
        Notice policy = notice(2, "희망장학금", "한빛장학재단", "○ 본 장학재단 내 중복 신청 불가");

        assertThat(found(notice(1, "성적우수장학금", "한빛장학재단", NO_LIMIT), policy)).isPresent();
        assertThat(found(notice(1, "성적우수장학금", "푸른장학재단", NO_LIMIT), policy)).isEmpty();
    }

    @Test
    void 이름에_종류가_없는_장학금은_기관_이름으로_안다() {
        Notice policy = notice(2, "성적우수", "한빛장학회", "○ 타 장학금 중복 불가");

        assertThat(found(notice(1, "꿈나래", "푸른장학재단", NO_LIMIT), policy)).isPresent();
        assertThat(found(notice(1, "취업 후 상환 학자금대출", "한국장학재단", NO_LIMIT), policy)).isEmpty();
    }

    @Test
    void 다른_줄에_함께_받을_수_있다고_적었으면_찾지_않는다() {
        Notice policy = notice(2, "희망장학금", "○ 국가장학금과 중복수혜 가능\n○ 타 외부 장학금과 중복 수혜 불가능");

        assertThat(found(notice(1, "국가장학금 Ⅰ유형 (학생직접지원형)", NO_LIMIT), policy)).isEmpty();
        assertThat(found(notice(1, "푸른장학금", NO_LIMIT), policy)).isPresent();
    }

    @Test
    void 보려는_정책의_공고를_먼저_쓰고_자기_자신과는_비교하지_않는다() {
        Notice tracked = notice(1, "푸른장학금", "○ 타 장학금 중복 불가");

        assertThat(found(tracked, notice(2, "희망장학금", "○ 다른 장학금과 중복 불가")).map(Found::sentence))
                .contains("다른 장학금과 중복 불가");
        assertThat(found(tracked, tracked)).isEmpty();
    }

    @Test
    void 등록된_관계가_있으면_문장보다_먼저_본다() {
        Notice tracked = notice(1, "푸른장학금", "○ 타 장학금 중복 불가");
        Notice policy = notice(2, "희망장학금", NO_LIMIT);

        // 함께 받을 수 있다고 등록했다
        assertThat(new DuplicateLimits(List.of(tracked), Set.of(), Set.of(new DuplicateLimits.Pair(1L, 2L))).of(policy)).isEmpty();
        // 제한이 있다고 등록했지만 공고 문장은 없다
        assertThat(new DuplicateLimits(List.of(notice(1, "K-패스", NO_LIMIT)), Set.of(2L), Set.of()).of(policy))
                .contains(new Found(null, false, null, "https://example.com/2"));
        // 제한이 있다고 등록했고 공고 문장도 있으면 문장까지 준다
        assertThat(new DuplicateLimits(List.of(tracked), Set.of(2L), Set.of()).of(policy)).get()
                .extracting(Found::sentence).isEqualTo("타 장학금 중복 불가");
        assertThat(DuplicateLimits.NONE.of(policy)).isEmpty();
    }

    private static Optional<Found> found(Notice tracked, Notice policy) {
        return new DuplicateLimits(List.of(tracked), Set.of(), Set.of()).of(policy);
    }

    private static Notice notice(long id, String name, String text) {
        return notice(id, name, "기관 " + id, text);
    }

    private static Notice notice(long id, String name, String organization, String text) {
        return new Notice(id, name, organization, List.of(text), "https://example.com/" + id);
    }
}
