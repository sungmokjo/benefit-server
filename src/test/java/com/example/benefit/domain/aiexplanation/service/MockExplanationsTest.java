package com.example.benefit.domain.aiexplanation.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.aiexplanation.dto.ExampleContent;
import com.example.benefit.domain.aiexplanation.dto.SummaryContent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MockExplanationsTest {

    @Test
    void 원문을_그대로_옮기고_진짜_AI_설명과_같은_검사를_통과한다() {
        PolicySource source = source("target", "○ 지원대상\n - 만 19~34세 무주택 청년\n - 부모와 따로 사는 사람",
                "selectionCriteria", "○ 소득 기준: 중위소득 60% 이하",
                "supportContent", "월세를 매달 20만 원까지 지원해요",
                "applyPeriod", "2026.12.1 ~ 2026.12.31", "applyMethod", "주민센터 방문 신청");

        SummaryContent content = MockExplanations.summary(source);

        assertThat(content.summary3Lines()).containsExactly(
                "지원 내용: 월세를 매달 20만 원까지 지원해요",
                "대상: 만 19~34세 무주택 청년 · 부모와 따로 사는 사람",
                "신청: 2026.12.1 ~ 2026.12.31 · 주민센터 방문 신청");
        assertThat(content.plainTarget()).isEqualTo("만 19~34세 무주택 청년 · 부모와 따로 사는 사람");
        assertThat(content.plainConditions()).isEqualTo("소득 기준: 중위소득 60% 이하");
        assertThat(AiSummaryGenerator.validate(content, source, List.of())).isEmpty();
    }

    @Test
    void 원문에_없는_칸은_지어내지_않고_원문을_보라고_한다() {
        SummaryContent content = MockExplanations.summary(source("supportContent", "재학생과 졸업생에게 취업 상담을 제공"));

        assertThat(content.summary3Lines()).containsExactly(
                "지원 내용: 재학생과 졸업생에게 취업 상담을 제공",
                "누가 대상인지는 원문에서 확인해 주세요.",
                "신청 기간과 방법은 원문에서 확인해 주세요.");
        assertThat(content.plainTarget()).isNull();
        assertThat(content.plainConditions()).isNull();
    }

    @Test
    void 자격을_단정하는_원문은_옮기지_않는다() {
        SummaryContent content = MockExplanations.summary(source("target", "관내 청년은 무조건 받을 수 있습니다"));

        assertThat(content.summary3Lines().get(1)).isEqualTo("누가 대상인지는 원문에서 확인해 주세요.");
        assertThat(content.plainTarget()).isNull();
    }

    @Test
    void 제외_대상_같은_제목은_남겨서_뜻이_뒤집히지_않게_한다() {
        SummaryContent content = MockExplanations.summary(source(
                "target", "제외대상:\n가. 휴업 또는 폐업 중인 업체",
                "supportContent", "지원내용\n- 월세 지원\n지원대상\n- 무주택 청년"));

        assertThat(content.plainTarget()).isEqualTo("제외대상: 휴업 또는 폐업 중인 업체");
        assertThat(content.summary3Lines().getFirst()).isEqualTo("지원 내용: 월세 지원 · 지원대상: 무주택 청년");
    }

    @Test
    void 화면의_제목과_겹치는_제목은_빼고_제목만_남은_끝은_자른다() {
        String support = "무주택 청년에게 임차보증금 이자를 지원하고 이사 비용과 중개 보수까지 함께 지원하는 사업으로 해마다 예산 범위에서 운영하는 사업";

        SummaryContent content = MockExplanations.summary(source(
                "target", "❍ 지원대상 : 관내에 사는 청년", "applyMethod", "(신청방법) 방문 신청",
                "supportContent", support + "\n지원대상:\n" + "관내에 주소를 둔 ".repeat(10)));

        assertThat(content.summary3Lines()).containsExactly(
                "지원 내용: " + support + "…", "대상: 관내에 사는 청년", "신청: 방문 신청");
    }

    @Test
    void 요약의_대상은_짧게_쓰고_자세한_대상은_아래_칸에_쓴다() {
        SummaryContent content = MockExplanations.summary(source("target",
                "경남에 사는 만 19~39세 청년이 세대주인 무주택 가구\n중위소득 60% 초과 150% 이하인 가구\n부모와 따로 사는 사람"));

        assertThat(content.summary3Lines().get(1)).isEqualTo("대상: 경남에 사는 만 19~39세 청년이 세대주인 무주택 가구 · 중위소득 60% 초과 150% 이하인 가구…");
        assertThat(content.plainTarget()).endsWith("이하인 가구 · 부모와 따로 사는 사람");
    }

    @Test
    void 옮기지_않는_줄이_나오면_거기서_멈춘다() {
        SummaryContent content = MockExplanations.summary(source("target", "관내 청년\n아래는 무조건 제외\n- 휴업 중인 업체"));

        assertThat(content.plainTarget()).isEqualTo("관내 청년…");
    }

    @Test
    void 긴_원문은_문장이_끝나는_곳에서_자르고_줄였다고_표시한다() {
        String first = "청년에게 창업 공간을 빌려주고 상담과 교육을 제공합니다.";
        String second = " 읍.면.동 주민센터에서 신청하면 사업 계획서 작성도 도와드립니다.";
        PolicySource source = source("supportContent", first + second + " 창업한 뒤에는 세무와 노무 상담을 함께 받습니다.".repeat(5));

        SummaryContent content = MockExplanations.summary(source);

        assertThat(content.summary3Lines().getFirst()).startsWith("지원 내용: " + first + second).endsWith("상담을 함께 받습니다.…");
        assertThat(content.citedSpans()).singleElement()
                .satisfies(span -> assertThat(source.fields().get("supportContent")).contains(span.text()));
    }

    @Test
    void 문장_중간에서_잘라_제외한다는_말을_빠뜨리지_않는다() {
        String target = "연제구에 사는 중학교 신입생. 단 부산광역시에 있는 중학교에 입학하는 신입생은 부산광역시 교육청에서 교복비를 지원하므로 연제구 지원 대상에서 제외";

        SummaryContent content = MockExplanations.summary(source("target", target + " ※ 문의: 연제구청 교육과"));

        assertThat(content.summary3Lines().get(1)).isEqualTo("대상: " + target + "…");
        assertThat(content.plainTarget()).as("다 들어가면 자르지 않는다").isEqualTo(target + " ※ 문의: 연제구청 교육과");
    }

    @Test
    void 옮기지_못한_줄이_있으면_표시한다() {
        String line = "관내에 주소를 두고 계속 거주한 청년 가구";

        SummaryContent content = MockExplanations.summary(source("target", (line + "\n").repeat(9)));

        assertThat(content.plainTarget()).startsWith(line + " · " + line).endsWith("…");
        assertThat(content.plainTarget().length()).isLessThanOrEqualTo(MockExplanations.MAX_LENGTH + 1);
    }

    @Test
    void 생활_예시는_자격을_말하지_않고_검사를_통과한다() {
        PolicySource source = source("target", "만 19~34세 무주택 청년", "supportContent", "월세를 매달 20만 원까지 지원해요");

        ExampleContent content = MockExplanations.examples(source, List.of("2인 가구", "중위소득 51~75%"));

        assertThat(content.examples()).containsExactly(
                "2인 가구, 중위소득 51~75%라면 이 조건에 맞는지 먼저 확인해 보세요. 만 19~34세 무주택 청년",
                "지원 내용은 이래요. 월세를 매달 20만 원까지 지원해요");
        assertThat(AiExampleService.validate(content, source, List.of("2인 가구", "중위소득 51~75%"), List.of())).isEmpty();
    }

    private static PolicySource source(String... namesAndTexts) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (int i = 0; i < namesAndTexts.length; i += 2) {
            fields.put(namesAndTexts[i], namesAndTexts[i + 1]);
        }
        return new PolicySource("청년 월세 지원", fields, false);
    }
}
