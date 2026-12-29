package com.example.benefit.domain.comparison.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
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
    void 한_문장이_다른_문장에_들어_있으면_긴_것만_준다() {
        String longer = "(제외대상자) 주거급여 수급자, 정부의 주거지원사업 참여자 제외";

        assertThat(DuplicateLimitSentences.find("○ 정부의 주거지원사업 참여자 제외\n○ " + longer)).containsExactly(longer);
        assertThat(DuplicateLimitSentences.find("○ " + longer + "\n○ 정부의 주거지원사업 참여자 제외")).containsExactly(longer);
    }

    @Test
    void 중복을_직접_말한_문장을_등록금_전액_이야기보다_먼저_준다() {
        assertThat(DuplicateLimitSentences.find("○ 등록금 전액을 면제받는 학교의 재학생은 선발하지 않음\n○ 장학금 이중수혜는 금지되어 있음"))
                .containsExactly("장학금 이중수혜는 금지되어 있음", "등록금 전액을 면제받는 학교의 재학생은 선발하지 않음");
    }

    @Test
    void 긴_문단은_제한을_적은_부분만_잘라_준다() {
        String before = "지원 대상은 관내에 주민등록을 두고 실제 거주하는 청년이며 ".repeat(6);
        String after = " 자세한 서류와 신청 방법은 공고문을 확인해 주시기 바랍니다".repeat(6);

        assertThat(DuplicateLimitSentences.find(before + "국가장학금과 중복수혜 불가" + after)).singleElement().asString()
                .contains("국가장학금과 중복수혜 불가").startsWith("…").endsWith("…").hasSizeLessThanOrEqualTo(130);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "청년농업인 자립기반 구축사업(농업기술원)과 중복 신청 불가",
            "2026년 (재)횡성인재육성장학회 장학금 기수혜자는 중복신청 불가",
            "농촌주택 개량사업, 귀농귀촌팀 소관 주거·생활 부분 지원사업 기지원가구(1가구당 중복지원 불가)",
            "동일기업 중복지원 제한 : 동일연도 중앙부처 및 지자체 동일분야 자금(소상공인 경영개선자금 등) 기 수혜기업",
            "동일(유사)사업으로 우리구 또는 타 기관(시,구)에 중복 제출한 경우 지원 제외",
            "당해 연도 내 유사 장학금 수혜자 지원 불가",
            "빛고을장학금 항목 간 중복 지급 불가"})
    void 다른_지원을_가리키는_말이_있으면_한_번만_준다는_말이_섞여도_찾는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).containsExactly(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "국가장학금 및 당해 학기 전액장학금을 받은 자는 신청 불가",
            "동대문구에 거주하고 있는 국가보훈대상자(단, 서울시 참전명예수당 수급자 제외)",
            "청년후계농 영농정착지원금을 지원받고 있는 경우 사업대상에서 제외",
            "생계급여 중복 여부 관계없이 지원하되, 에너지 바우처 지원대상자는 제외",
            "국가장학금 등 등록금성 장학금 수혜자 제외",
            "통장자녀장학금/저소득 주민자녀 장학금을 지원 받은 학생 제외",
            "85세 이상 노인(단, 기초연금 수급자 제외)",
            "대학생 중 '한국장학재단 푸른등대 K원전 장학금'·'발전소 주변지역 인재 육성 장학금' 수혜자는 신청불가"})
    void 함께_못_받는_지원의_이름을_바로_적은_문장도_찾는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).containsExactly(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "생계급여 또는 의료급여 수급자(시설수급자 등 제외)",
            "장애수당 수급자, 장애아동수당 수급자(차상위초과자 제외), 저소득한부모가족",
            "기초연금 수급자 중 시설 입소자 제외",
            "기초의료급여 수급자 중 간병을 해줄 보호자가 없는 자",
            "구직급여 수급 중 발생한 질병으로 취업이 불가능하여 실업인정을 받지 못한 날에 지급",
            "과거에 실업급여를 받았을 경우 인정받았던 피보험 기간은 제외",
            "주거급여 수급자 자부담을 제외한 실제 보증금액",
            "전몰군경자녀수당을 받는 자의 대학 재학 자녀(수당을 받지 않는 유자녀 포함)",
            "취소 및 무단 결근으로 타 지원자와 참여부서의 피해가 발생하면 지원을 제한함",
            "배우자 복지수당 대상자 사망 시, 유족에게 사망위로금 30만원 현금지원",
            "다른 사업 참여자에게도 지원금지급",
            "입주권을 소유한 자가 지원금을 받은 사실이 확인될 경우 지원금 환수",
            "재학 중 2회 이상 장학금을 받은 자 선발 제외",
            "유사 돌봄서비스 대상자로 결정될 때까지 돌볼 사람이 없는 경우",
            "의료급여 수급자는 제외"})
    void 지원_이름이_나와도_그_지원을_받는_사람을_빼는_문장이_아니면_찾지_않는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).isEmpty();
    }

    @Test
    void 중복을_직접_말한_문장을_지원_이름만_적은_문장보다_먼저_준다() {
        assertThat(DuplicateLimitSentences.find("○ 주거급여 수급자 제외\n○ 실업급여 수급자 제외\n○ 타 지자체 월세 지원과 중복 수혜 불가"))
                .containsExactly("타 지자체 월세 지원과 중복 수혜 불가", "주거급여 수급자 제외");
        assertThat(DuplicateLimitSentences.find("○ 실업급여 수급자 제외\n○ 중복지원 불가")).containsExactly("중복지원 불가", "실업급여 수급자 제외");
    }

    @Test
    void 이름_뒤에_등과를_붙인_제한도_무엇과의_중복인지_적힌_문장이다() {
        assertThat(DuplicateLimitSentences.find("※ 중복수혜 불가 : 유형별 이용권 간, 동구평생교육바우처\n* 타 평생교육이용권 등과 중복수혜 불가"))
                .containsExactly("중복수혜 불가 : 유형별 이용권 간, 동구평생교육바우처", "타 평생교육이용권 등과 중복수혜 불가");
    }

    @Test
    void 제목이_아니라_조건_가운데_하나면_다음_줄을_붙이지_않는다() {
        assertThat(DuplicateLimitSentences.find("양육공백 발생\n자녀양육 정부지원 중복 금지 기준\n기준중위소득 250% 이하인 가정"))
                .containsExactly("자녀양육 정부지원 중복 금지 기준");
        assertThat(DuplicateLimitSentences.find("○ 본 사업 기 지원가구(1가구당 중복지원 불가)")).isEmpty();
        assertThat(DuplicateLimitSentences.find("○ 시술 ❶과 ❷ 중복지원 불가")).containsExactly("시술 ❶과 ❷ 중복지원 불가");
    }

    @Test
    void 이_정책이나_이_기관의_지원을_받은_사람을_빼는_문장은_찾지_않는다() {
        List<String> own = List.of("울진사랑특별장학금", "(재)울진군장학재단");

        assertThat(DuplicateLimitSentences.findFor(own, "○ 울진사랑특별장학금을 받았던 경우 지급 제외")).isEmpty();
        assertThat(DuplicateLimitSentences.findFor(own, "○ 울진군장학재단 장학금을 받은 자는 지원 불가")).isEmpty();
        assertThat(DuplicateLimitSentences.findFor(own, "○ 울진군장학재단으로부터 장학금을 받은 자는 지원 불가")).isEmpty();
        assertThat(DuplicateLimitSentences.findFor(List.of("동행장학금", "재단법인 우양"), "[자격 제한]\n○ 현재 우양재단 장학금 수혜자")).isEmpty();
        assertThat(DuplicateLimitSentences.findFor(own, "○ 기존 장학금 수혜자는 선발 시 제외")).isEmpty();
        assertThat(DuplicateLimitSentences.findFor(List.of("곡성군 청년 월세 지원사업"), "[참여 제한 대상]\n○ 곡성군 청년 월세 지원사업 기수혜자")).isEmpty();
        assertThat(DuplicateLimitSentences.findFor(own, "[자격 제한]\n○ 휴학 전 울진군 대학생장학금을 지급받은 복학생")).isEmpty();
        assertThat(DuplicateLimitSentences.findFor(own, "○ 국가장학금을 받은 자는 지원 불가"))
                .containsExactly("국가장학금을 받은 자는 지원 불가");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "중복수혜 불가 조건은 없으며 다른 지원사업 수혜 여부와 관계없이 구매 가능",
            "타 장학금 수혜자도 지원 제외되지 않음",
            "타 장학금 수혜자도 신청할 수 있으며 제외하지 않습니다",
            "타 지원금과 중복 수혜 여부를 따지지 않음",
            "타 장학금과 중복수혜 여부는 상관없음",
            "다른 사업과 중복 참여하여도 불이익 없음"})
    void 제한이_없다는_문장은_찾지_않는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1인 1회, 다른 사람 명의로 중복신청 불가",
            "다른 가족 명의로 1인 1회 중복지원 불가",
            "가산점의 경우 2개 항목 중복 적용 불가",
            "우대금리는 다음과 같습니다. (중복적용 불가)",
            "위 수당별 중복지급 안됨",
            "아래 1~12항목별 중복지원 불가",
            "일자리우수기업 : 1%p 추가 지원(항목별 중복 불가)"})
    void 한_사람이_두_번_신청하거나_정책_안의_항목이_겹치는_이야기는_찾지_않는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "타 장학금을 수혜하지 않는 학생 우선 선발",
            "타 기관 장학금 미수혜자 우선선발 예정",
            "타 장학금을 받지 않는 학생 우대",
            "다른 장학금을 받지 않는 학생에게 우선 지원",
            "중복지원 방지 확약서 제출 후 신청",
            "기업·타 재단 장학금 등 중복수혜 받지 않는 자 우선 고려",
            "지원하는 예비예술인도 중복되지 않으며, 주제나 내용도 서로 다른 것이어야 함",
            "국내·외 타 레지던시 입주 기간과 중복되지 않는 자",
            "지원신청서, 학자금 중복지원방지 동의서 등 구비하여 구·군 신청",
            "중복지급 등 지원 제한대상에 해당하는 지 확인",
            "중복참여 방지 대상에서 제외"})
    void 먼저_뽑는다는_안내나_겹치지_않는_조건이나_서류와_절차는_찾지_않는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "정부 및 지방자치단체 유사사업 참여자",
            "당해 연도 유사 장학금 수혜자",
            "다른 장학금이나 이와 유사한 학비면제 혜택을 받은 조합원자녀",
            "유사 지원사업에 참여하여 지원을 받고 있는자(사업 완료자는 가능)",
            "중앙정부, 지자체 유사 자산형성지원사업 참여 중 또는 기수혜자",
            "타 교외장학금 수혜자",
            "노인장기요양보험법 등 타 법령에 의해 지원받은 자 또는 타 법령에 의해 우선지원 받을 수 있는 자",
            "타 외부재단 장학금을 받는 자",
            "타 학업지원 및 생활비 장학금 수혜자",
            "희귀질환자 의료비지원 대상자, 기타 타법에 의한 의료비 지원대상자",
            "지방자치단체·기타 장학 관련 단체로부터 장학금을 받은 대학생 중 등록금 범위 초과 장학금 수혜자",
            "재정지원 일자리사업 등 타 지원사업 참여자",
            "국가/지방자치단체 및 타장학법인으로부터 장학금을 중복으로 받은 사실이 발생 또는 발견된 때",
            "재단이 허용하지 않는 타장학금 중복 수혜",
            "장학금 중복수혜"})
    void 제한_대상_칸에서는_이름이나_중복이라는_말만_있어도_찾는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("[자격 제한]\n○ 휴학생\n○ " + sentence)).containsExactly(sentence);
        assertThat(DuplicateLimitSentences.find("[자격 제한]\n○ 타 장학금과 중복수혜 가능")).isEmpty();
        assertThat(DuplicateLimitSentences.find("[자격 제한]\n○ 중복수혜 불가 조건은 없으며 다른 지원사업 수혜 여부와 관계없이 구매 가능")).isEmpty();
    }

    @Test
    void 공고가_직접_쓴_제외_대상_제목_아래도_제한_대상_칸으로_본다() {
        String sentence = "다른 법령이나 조례에 따른 동일·유사한 사유로 지원을 받은 경우";

        for (String heading : List.of("○ 제외대상", "※ 지원제외 대상", "(제외대상)", "2. 지급 제외자", "○아래와 같은 대상은 제외",
                "○ 선정기준(신청제한)", "- 지급 제한")) {
            assertThat(DuplicateLimitSentences.find("○ 만 19세 이상\n" + heading + "\n · 관내에 주소가 없는 자\n · " + sentence))
                    .as(heading).containsExactly(sentence);
        }
        assertThat(DuplicateLimitSentences.find("※ 지원 제외\n\n - 관외 거주자\n\n - " + sentence)).containsExactly(sentence);
        assertThat(DuplicateLimitSentences.find("(제외대상)\n관외 거주자\n" + sentence)).containsExactly(sentence);
        assertThat(DuplicateLimitSentences.find("만 19세 이상\n\n지원제외대상\n- 주택 지원사업 수혜자\n: 청년월세 지원사업 등\n- " + sentence))
                .containsExactly(sentence, "주택 지원사업 수혜자");
        assertThat(DuplicateLimitSentences.find("(제외대상)\n- 관외 거주자\n(우대대상)\n- " + sentence)).isEmpty();
        assertThat(DuplicateLimitSentences.find("○ 제외대상\n - 관외 거주자\n○ 우대 대상\n - " + sentence)).isEmpty();
        assertThat(DuplicateLimitSentences.find("- 제외대상\n- " + sentence)).isEmpty();
    }

    @Test
    void 제목_아래에_조건을_적은_공고는_조건까지_준다() {
        assertThat(DuplicateLimitSentences.find("""
                ○ 만 65세 미만

                ※ 중복수혜불가 조건
                ○ 아래의 유사 돌봄 서비스를 받고 있는 자
                 - 장애인 활동 지원 서비스, 노인장기요양보험급여 수급자
                ○ 보장시설 입소자"""))
                .containsExactly("중복수혜불가 조건: 아래의 유사 돌봄 서비스를 받고 있는 자 · 장애인 활동 지원 서비스, 노인장기요양보험급여 수급자"
                        + " · 보장시설 입소자");
        assertThat(DuplicateLimitSentences.find("○ 중복수혜 불가 조건\n - 긴급복지 사회복지시설 이용 지원\n○ 약 90% 할인된 가격으로 지원"))
                .containsExactly("중복수혜 불가 조건: 긴급복지 사회복지시설 이용 지원");
        assertThat(DuplicateLimitSentences.find("○ 중복수혜불가 조건\n○ 신청 방법은 홈페이지 참고")).isEmpty();
        assertThat(DuplicateLimitSentences.find("○ 중복수혜불가 조건")).isEmpty();
    }

    @Test
    void 제목_아래_조건이_길면_끝을_줄인다() {
        String items = "\n - 아주 긴 이름의 해외시장 개척 사업에 선정된 기업 또는 그 특수관계 기업".repeat(10);

        assertThat(DuplicateLimitSentences.find("○ 중복수혜불가 조건" + items)).singleElement().asString()
                .startsWith("중복수혜불가 조건: 아주 긴 이름의").endsWith("…").hasSizeLessThanOrEqualTo(210);
    }

    @Test
    void 제한_바로_뒤에_적은_예외를_함께_준다() {
        assertThat(DuplicateLimitSentences.find("[자격 제한]\n○ 타 기관으로부터 장학금을 받는 학생○ 다만 장학금 총액이 등록금보다 적을 경우에는 예외○ 휴학생"))
                .containsExactly("타 기관으로부터 장학금을 받는 학생 다만 장학금 총액이 등록금보다 적을 경우에는 예외");
        assertThat(DuplicateLimitSentences.find("- 물리치료와 중복 지원 불가\n ※ 단, 언어치료를 받지 않을 경우 지원 가능\n- 문의처"))
                .containsExactly("물리치료와 중복 지원 불가 단, 언어치료를 받지 않을 경우 지원 가능");
        assertThat(DuplicateLimitSentences.find("○ 타 장학금 중복수혜 불가함. 단, 국가장학금은 중복수혜 가능함."))
                .containsExactly("타 장학금 중복수혜 불가함. 단, 국가장학금은 중복수혜 가능함.");
        assertThat(DuplicateLimitSentences.find("② 다른 기관의 직접일자리사업에 반복참여 한 경우 1년 참여 제한\n  ※ 예외 : 65세 이상 고령자, 중증장애인 등"))
                .containsExactly("다른 기관의 직접일자리사업에 반복참여 한 경우 1년 참여 제한 예외 : 65세 이상 고령자, 중증장애인 등");
        assertThat(DuplicateLimitSentences.find("○ 타 보험과 중복 지급 불가\n(단, 입원의료비 발생시 1인당 20만원 한도 보장)"))
                .containsExactly("타 보험과 중복 지급 불가 (단, 입원의료비 발생시 1인당 20만원 한도 보장)");
        assertThat(DuplicateLimitSentences.find("○ 만 19세 이상\n○ 단, 타 장학금 중복수혜 불가")).containsExactly("단, 타 장학금 중복수혜 불가");
    }

    @Test
    void 이름을_가운뎃점이나_줄표로_이은_문장은_나누지_않는다() {
        assertThat(DuplicateLimitSentences.find("○ 국가장학금 · 교내장학금 등과 중복수혜 불가")).containsExactly("국가장학금 · 교내장학금 등과 중복수혜 불가");
        assertThat(DuplicateLimitSentences.find("○ 국가장학금 - 교내장학금 중복수혜 불가")).containsExactly("국가장학금 - 교내장학금 중복수혜 불가");
        assertThat(DuplicateLimitSentences.find("- 일반노인 70%(자부담30%) - 다른 법령에 따라 보행기를 지원 받은 자는 지원대상에서 제외"))
                .containsExactly("다른 법령에 따라 보행기를 지원 받은 자는 지원대상에서 제외");
        assertThat(DuplicateLimitSentences.find("※ 유의 사항   - 관내 거주자만 지원   - 타 사업과 중복지원 불가")).containsExactly("타 사업과 중복지원 불가");
    }

    @Test
    void 대괄호로_묶은_줄에_적힌_제한도_찾고_칸_안의_작은_제목은_건너뛴다() {
        assertThat(DuplicateLimitSentences.find("[타 장학금 중복수혜 불가]")).containsExactly("타 장학금 중복수혜 불가");
        assertThat(DuplicateLimitSentences.find("[참여 제한 대상]\n[공통]\n- 타 기관 장학금 수혜자")).containsExactly("타 기관 장학금 수혜자");
        assertThat(DuplicateLimitSentences.find("[자격 제한]\n해당없음\n\n[추천 필요 여부]\n○ 타 기관 장학금 수혜자")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-", "1. ", "○", "· "})
    void 기호가_아주_길게_이어진_줄도_읽는다(String mark) {
        assertThat(DuplicateLimitSentences.find(mark.repeat(30_000) + "\n○ 타 장학금 중복수혜 불가")).containsExactly("타 장학금 중복수혜 불가");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "타 장학금 비수혜자",
            "공고일 현재 국가장학금과 교내장학금을 제외한 타 장학금 비 수혜자",
            "경로식당 이용이 어려운 저소득 어르신으로 유사서비스 미수혜자",
            "2025년 2학기 타 장학금을 받지 아니한 자",
            "국가 또는 지자체의 유사 사업에 참여하여 수당을 지원받은 지 6개월이 지나지 아니한 자",
            "다른 법령이나 조례에 따라 지원을 받고 있지 아니할 경우 감면한다",
            "신청 당시 장기요양·일상돌봄 등 다른 공적 돌봄서비스를 이용하고 있지 않은 경우",
            "85세 이상 어르신 (기초연금 미수급자)",
            "장애인 활동지원급여, 장기요양급여, 노인맞춤돌봄서비스 미수급자",
            "저소득층 기저귀 지원사업 미수급 가구"})
    void 다른_지원을_받지_않는_사람만_받는다는_문장도_찾는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).containsExactly(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "다른법령에 의해 지원금을 지급받는 사람에 대하여 그 차액을 지급",
            "타 법률에 의해 장례비 지원받은 경우 차액 지원",
            "등록금의 범위 내(타 장학금 수령시 차액지원)",
            "국가, 지자체, 공공기관 등에서 지원하는 타 장학금 수혜자는 차액만 범위 내 지원",
            "보건복지부 여성장애인 출산비와 중복 시 그 차액만 지급",
            "해당 학기 등록금에서 타 장학금 수혜금액을 차감하고 부족한 금액을 지급",
            "타 장학금 수령액을 공제하고 지급",
            "타 지자체 유사사업(근속 유도사업, 청년(재직자)내일채움공제, 일자리 채움 지원금 등)에 참여 중인 자 제외",
            "타 장학금의 총액이 등록금액을 초과하지 않아야함",
            "타 장학금과 이중수혜 대상인 경우 총액이 등록금을 초과하지 않는 경우 중복 수혜 가능",
            "학자금대출과 타 장학금이 해당 학기 등록금을 초과시 제외"})
    void 다른_지원을_받으면_줄여서_준다는_문장도_찾는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).containsExactly(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "재단 내 장학금 신청 2개 이상 동시 지원 불가",
            "진흥원 장학금 동시 지원 불가",
            "정부지원사업 대상자 중복 제외",
            "체육복 및 교복은 교육청사업과 중복으로 다자녀학생 교육비 지원 항목에서 제외",
            "기초연금수급자로서 유사중복사업 자격에 해당되지 않는 자",
            "중복할인의 경우 유리한 하나만 적용",
            "제1항 및 제2항의 규정에 중복으로 해당될 경우 유리한 한 가지 항목만 적용한다."})
    void 동시나_중복을_다르게_쓴_제한도_찾는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).containsExactly(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "타 장학금 수여자 제외",
            "장애인 보호자(시설입소 장애인 및 유사사업 선정자 제외)",
            "본 사업과 유사한 장학사업 신청한 자 지원 불가",
            "다른법령에 의해 동일한 지원(월동비)이 되는 자는 제외",
            "최근 2년 이내 타 기관(서울시, 한국정보화진흥원 등)에서 수혜이력이 있는 경우 보급대상에서 제외",
            "동일학기에 한국장학재단에서 운영 중인 타 장학금 장학생 자격 유지자 제외",
            "국가·자치단체·학교 등으로부터 등록금 전액을 지원받는 경우 선발 제외",
            "국가 또는 지방자치단체, 학교, 민간단체로부터 장학금을 받지 않는 학생",
            "직전학기 등록금 전액을 지원받은 대학생 제외",
            "등록금을 전액 면제·지원받고 있지 않은 학생"})
    void 다른_곳에서_지원받는_사람을_빼는_여러_표현을_찾는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).containsExactly(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "다만 참전명예수당을 지급받는 사람 제외",
            "단, 관련법령에 의한 소년소녀가정 지원금, 가정위탁아동양육비를 지원받는 세대는 제외",
            "임산부생활건강지원서비스, 성인심리지원서비스 제공받는 중이면 신청불가",
            "저소득층 방과후학교 자유수강권 수혜학생 지원 제외",
            "박사과정생연구장려금지원사업 기 수혜자는 신청불가"})
    void 수당과_서비스와_사업의_이름을_바로_적은_문장도_찾는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).containsExactly(sentence);
    }

    @Test
    void 지원_이름에_담당_기관의_이름과_같은_낱말이_있어도_다른_지원이면_찾는다() {
        List<String> own = List.of("장애아동수당", "보건복지부 장애인자립기반과");

        assertThat(DuplicateLimitSentences.findFor(own, "○ 재학 중인 자는 포함(단, 장애인연금을 받는 경우 제외)"))
                .containsExactly("재학 중인 자는 포함(단, 장애인연금을 받는 경우 제외)");
        assertThat(DuplicateLimitSentences.findFor(List.of("인천시 청년월세 지원사업", "인천광역시"), "○ 전국 지자체 월세사업 또는 국토부 시행 월세지원사업 수혜 중인 자 제외"))
                .containsExactly("전국 지자체 월세사업 또는 국토부 시행 월세지원사업 수혜 중인 자 제외");
        assertThat(DuplicateLimitSentences.findFor(List.of("청년농업인 영농정착 지원사업"), "○ 과거 영농정착지원금을 받은 사실이 있는 자 제외")).isEmpty();
    }

    @Test
    void 제외_대상_말머리_뒤에_쌍점이_없어도_제한_대상으로_본다() {
        assertThat(DuplicateLimitSentences.find("○ (제외대상) 미용 목적 및 유사 사업(재정투입 안경지원) 기 지원자"))
                .containsExactly("(제외대상) 미용 목적 및 유사 사업(재정투입 안경지원) 기 지원자");
        assertThat(DuplicateLimitSentences.find("○ 지급 제외 대상자 : 타 기관(부서) 난방비 수급자"))
                .containsExactly("지급 제외 대상자 : 타 기관(부서) 난방비 수급자");
        assertThat(DuplicateLimitSentences.find("[참여 제한 대상]\n○ 국가로부터 통합돌봄서비스와 유사한 낮시간 지원서비스를 받는 자"))
                .containsExactly("국가로부터 통합돌봄서비스와 유사한 낮시간 지원서비스를 받는 자");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "생활비 명목으로 타 장학금과 등록금 범위 초과하여 지급 가능",
            "동 순위일 경우 군인연금 미수령자, 전역일이 빠른 사람 순으로 한다",
            "지방세 체납자(다만, 어업인수당 지급대상자 확정 전까지 납부한 경우는 제외)",
            "타 기관 장학금 미수혜자 우선선발 예정",
            "본인부담금과의 차액은 국고에서 지원",
            "형제나 자매 동시 신청 시 중복지급 불가",
            "취업활동 병행이 가능한 방송통신대학 재학생은 참여 가능",
            "본 사업 참여자는 제외",
            "인터넷으로 서비스를 이용하지 않는 경우 방문 신청",
            "장애인활동지원서비스를 받지 못하는 경우에도 신청 가능",
            "사업 참여를 포기한 경우 지원금 지급 제외",
            "대중교통 이용 중 상해 사망한 경우(만15세 미만자 제외)",
            "초과학기 등록금은 지원하지 않음",
            "유사사업 지원 등의 사유로 지원 취소되어 잔액이 생기면 차상위초과자 지원 가능",
            "월 120시간(법정급여 미수급자) / 월 60시간(법정급여 수급자)",
            "특수교육 관련서비스 미 이용자: 월 최대 20만원 지원",
            "반환·철회 등으로 실제 국가나 자치단체로부터 지원금을 수령하지 않은 경우 지원 가능",
            "정부로부터 인건비를 지원받지 못하는 민간어린이집의 보육료 지원",
            "참여수당 지급받은 이력이 없으면 횟수에서 제외",
            "부부 중 1인이라도 장려금을 지원 받은 이력이 있으면 지원 불가",
            "타 장학금을 받고 있지 아니한 자 우선권",
            "유사사업(청년내일채움공제 등) 가입자도 신청할 수 있음",
            "유사사업(내일채움공제 등) 참여자 우대",
            "타 장학금 수혜 금액은 소득공제 대상이 아님"})
    void 비슷한_낱말이_있어도_다른_지원과의_제한이_아니면_찾지_않는다(String sentence) {
        assertThat(DuplicateLimitSentences.find("○ " + sentence)).isEmpty();
    }

    @Test
    void 원문이_없으면_빈_목록이다() {
        assertThat(DuplicateLimitSentences.find(null, "", "  ")).isEmpty();
    }
}
