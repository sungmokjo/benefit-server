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
            "저소득 국민건강보험료 지원 | 저소득층 건강보험료 지원 | 다른 법률에 따라 보험료를 지원받는 가구 제외",
            // '타' 바로 뒤에 지원 이름이 온 문장
            "국가장학금 Ⅰ유형 (학생직접지원형) | 대학 학자금 대출이자 지원 | 타 장학금 또는 이장명목 중복수혜자",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 대학생 생활비 지원 | 등록금을 전액 지원받은 학생 제외",
            // 허용이나 예외처럼 보이는 말이 있어도 제한하는 문장
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | 한국장학재단 국가장학금과 중복수혜 불가, 생활비 장학금은 가능",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | 단, 국가장학금과 중복수혜 불가, 교내장학금은 가능",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 성옥장학생 | 국가장학금 및 교내외 장학금 이중수혜자",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | (예외 없이 적용) 국가장학금 수혜자 제외",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 성옥장학생 | 국가장학금 및 교외 장학금 이중수혜자",
            // 받는 사람이어야 한다는 조건처럼 보이지만 빼는 문장
            "구직급여 | 청년 취업 교육 | 구직급여 수급자 중복 참여 불가",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 대학생 생활비 지원 | 국가장학금 수혜자 중복 지원 불가",
            "구직급여 | 청년 취업 교육 | 구직급여 수급자로 확인된 자 제외",
            // 한 기관 안의 이야기처럼 보이지만 다른 지원의 이름을 적은 문장
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | 국가장학금과 본 장학금 간 중복수혜 불가",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 희망장학금 | 국가장학금 수혜자 및 재단 내 장학금 수혜자 제외",
            "주거급여(맞춤형 급여) | 청년 이사 지원 | 주거급여와 본 사업 간 중복 지원 불가",
            "구직급여 | 청년 취업 교육 | 구직급여 수급기간 중복 참여 불가",
            "주거비장학금 | 강진 청년 주거비 지원사업 | 타 주거지원 사업 및 유사사업을 수혜중인 자 제외",
            // 처지를 뜻하는 말과 비슷해도 지원의 이름인 정책
            "생계급여 | 유급병가비 지원 | 중복지원 불가: 국민기초생활보장 생계급여, 긴급복지 생계급여 수혜자 또는 신청예정자",
            "의료급여(요양비) | 투석비 지원 | 제외대상 : 의료급여대상자 및 희귀난치성질환자 의료비 지원대상자, 기타 타 법령으로 지원 받는 자",
            "차상위 본인부담 경감대상자 지원 | 투석비 지원 | 차상위본인부담경감대상자, 기타 타 법령으로 지원받는 사람은 제외",
            "입양가정위탁아동 심리치료 지원 | 영유아 발달 지원 | 아동·청소년심리지원서비스, 발달재활서비스 제공받는 중이면 신청불가",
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
            "신생아 상해 보험료 지원 | 저소득층 건강보험료 지원 | 다른 법령에 따라 건강보험료를 지원받는 경우 제외",
            "신생아 상해 보험료 지원 | 저소득층 건강보험료 지원 | 다른 법률에 따라 보험료를 지원받는 가구 제외",
            "임신부 교통비 지원 | 대학생 식권 지원 | 관외 대학생 재학생 교통비 지원과는 중복 지급 불가",
            "국토부 청년월세 지원 | 생활비장학금 | 강원인재원 「주거비 장학금」 장학생 중복 지원 불가",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 재능계발비 | 진흥원의 타 장학금과 중복 지원 불가",
            "국가장학금 Ⅰ유형 (학생직접지원형) | 재능계발비 | 본 재단의 타장학금 수혜자 제외",
            "생계급여 | 양육 지원 | 기초생활수급(생계급여) 중복 여부 관계없이 지원하되, 에너지바우처 지원 대상자는 제외",
            // 처지나 법의 이름과 같은 정책 이름
            "저소득층 지원 | 청년 월세 지원 | 저소득층 주거급여 대상자 제외",
            "국가유공자 지원 | 보훈명예수당 | 국가유공자 등 예우 및 지원에 관한 법률의 적용을 받는 사람(참전명예수당과 중복지급 불가)",
            "한부모가족 지원 | 냉난방비 지원 | 한부모가족지원사업 복지급여 대상자(에너지바우처 지원 대상 세대 제외)",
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
    void 신청할_수_있다는_말만으로는_함께_받을_수_있다고_보지_않는다() {
        Notice scholarship = notice(1, "국가장학금 Ⅰ유형 (학생직접지원형)", NO_LIMIT);
        assertThat(found(scholarship, notice(2, "희망장학금", "○ 국가장학금 신청 및 수혜가 가능한 대학의 재학생\n○ 국가장학금 수혜자 제외"))).isPresent();
        assertThat(found(scholarship, notice(2, "희망장학금", "○ 국가장학금 신청이 가능한 대학의 재학생\n○ 국가장학금 수혜자 제외"))).isPresent();
        Notice rent = notice(1, "대전 청년월세 지원사업", NO_LIMIT);
        assertThat(found(rent, notice(2, "청년 주거 지원", "○ 대전 청년월세 지원 종료 후 신청 가능\n○ 대전 청년월세 지원사업 수혜자 제외"))).isPresent();

        for (String allowed : List.of("국가장학금은 가능", "국가장학금 수혜자도 신청 가능", "국가장학금을 받는 경우는 지원 가능",
                "국가장학금 및 교내장학금 등록금액 이내 가능", "국가장학금과 함께 신청 가능", "국가장학금(한국장학재단)과 중복 수혜 가능하나 초과 금액은 환수")) {
            assertThat(found(scholarship, notice(2, "희망장학금", "○ 타 장학금 수혜자 제외\n○ " + allowed))).as(allowed).isEmpty();
        }
    }

    @Test
    void 제한_목록에_예외로_적은_지원은_제한하지_않는다() {
        Notice fund = notice(1, "융자 지원(긴급경영안정자금)", NO_LIMIT);
        String heading = "○ 중복수혜불가 조건\n - 정책자금을 3회 이상 지원받은 기업\n";

        assertThat(found(fund, notice(2, "창업기반지원자금", heading + " - (예외자금,방식) 긴급경영안정자금, 스케일업금융"))).isEmpty();
        assertThat(found(notice(1, "수출바우처 지원", NO_LIMIT), notice(2, "창업기반지원자금",
                heading + " - (신규지원 시 예외대상) 최근 1년간 수출실적 30만 달러 이상 기업"))).isEmpty();
        assertThat(found(fund, notice(2, "창업기반지원자금", heading + " - 긴급경영안정자금을 받은 기업"))).isPresent();
        assertThat(found(fund, notice(2, "창업기반지원자금", heading + " - 예외 없이 긴급경영안정자금을 받은 기업"))).isPresent();
    }

    @Test
    void 보여주려고_자른_문장이라도_공고에_적힌_이름은_모두_본다() {
        String others = "노인맞춤돌봄서비스, 가사간병 방문지원사업, 보훈재가복지서비스, 긴급돌봄서비스, 지역사회서비스 투자사업, 독거노인 응급안전안심서비스, 사회서비스원 긴급지원";
        Notice listedInOneLine = notice(2, "가사 도움 지원", "○ 노인장기요양보험, " + others + ", 치매안심센터 방문서비스 등 유사서비스 이용자 중복 지원 불가");
        assertThat(found(notice(1, "노인장기요양보험 급여", NO_LIMIT), listedInOneLine)).get()
                .extracting(Found::sentence).asString().startsWith("…").hasSizeLessThan(150);

        Notice listedBelow = notice(2, "해외 판로 지원", "○ 중복수혜불가 조건\n - " + "해외시장 개척 사업에 선정된 기업 또는 그 특수관계 기업 ".repeat(3)
                + "\n - " + "보조금을 부정하게 받아 참여가 제한된 기업 ".repeat(4) + "\n - 농림부, 해수부, 지자체 수출바우처사업");
        assertThat(found(notice(1, "수출바우처 지원", NO_LIMIT), listedBelow)).isPresent();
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

    @Test
    void 목록에_없어_이름만_적은_지원도_이름과_종류로_견준다() {
        Notice scholarship = notice(1, "희망장학금", "○ 타 장학금 중복수혜 불가");
        Notice rent = notice(2, "청년 월세 지원", "○ 주거급여 수급자 제외\n○ 유사사업 중복지원 불가");

        assertThat(foundByName("교내 성적장학금", scholarship)).get()
                .extracting(Found::trackedName, Found::inTrackedNotice, Found::sentence)
                .containsExactly("교내 성적장학금", false, "타 장학금 중복수혜 불가");
        assertThat(foundByName("주거급여", rent)).isPresent();
        assertThat(foundByName("월세", rent)).isPresent();
        assertThat(foundByName("교내 성적장학금", rent)).isEmpty();
        assertThat(foundByName("기타 (.*", scholarship)).isEmpty();
    }

    @Test
    void 이름만_적은_지원과_이름이_같은_정책은_그_지원으로_보고_알리지_않는다() {
        String text = "○ 타 장학금 중복수혜 불가";

        assertThat(foundByName("국가장학금", notice(1, "국가장학금(Ⅰ, Ⅱ유형) 지원", text))).isEmpty();
        assertThat(foundByName("국가 장학금", notice(1, "2026년 국가장학금", text))).isEmpty();
        assertThat(foundByName("국가장학금", notice(1, "희망장학금", text))).isPresent();
        // 여러 기관이 함께 쓰는 이름이면 같은 지원인지 알 수 없다
        assertThat(foundByName("성적장학금", notice(1, "성적장학금", text))).isPresent();
    }

    @Test
    void 흔히_부르는_이름만_적어도_정식_이름의_지원으로_견준다() {
        assertThat(foundByName("국장", notice(1, "희망장학금", "○ 국가장학금 수혜자 제외"))).get()
                .extracting(Found::trackedName).isEqualTo("국장");
        assertThat(foundByName("국장 1유형", notice(1, "희망장학금", "○ 국가장학금 수혜자 제외"))).isPresent();
        assertThat(foundByName("국취제", notice(1, "청년 구직 지원", "○ 국민취업지원제도와 중복 참여 불가"))).isPresent();
        assertThat(foundByName("산후도우미", notice(1, "산후조리비 지원", "○ 산모·신생아 건강관리 지원과 중복 지원 불가"))).isPresent();
        assertThat(foundByName("케이패스", notice(1, "청년 교통비 지원", "○ K-패스와 중복 지원 불가"))).isPresent();
        // 정식 이름의 정책이 곧 그 지원이다
        assertThat(foundByName("국장", notice(1, "국가장학금 Ⅰ유형", "○ 타 장학금 중복수혜 불가"))).isEmpty();
    }

    private static Optional<Found> foundByName(String name, Notice policy) {
        return new DuplicateLimits(List.of(Notice.named(name)), Set.of(), Set.of(new DuplicateLimits.Pair(1L, 2L))).of(policy);
    }

    private static Optional<Found> found(Notice tracked, Notice policy) {
        return new DuplicateLimits(List.of(tracked), Set.of(), Set.of()).of(policy);
    }

    private static Notice notice(long id, String name, String text) {
        return notice(id, name, "기관 " + id, text);
    }

    private static Notice notice(long id, String name, String organization, String text) {
        return new Notice(id, id, name, organization, List.of(text), "https://example.com/" + id);
    }
}
