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
    void 긴_원문은_낱말_사이에서_자르고_줄였다고_표시한다() {
        PolicySource source = source("supportContent", "청년에게 창업 공간을 빌려주고 상담과 교육을 ".repeat(10));

        SummaryContent content = MockExplanations.summary(source);

        String line = content.summary3Lines().getFirst();
        assertThat(line).endsWith("…").hasSizeLessThanOrEqualTo("지원 내용: ".length() + MockExplanations.MAX_LENGTH + 1);
        assertThat(content.citedSpans()).singleElement()
                .satisfies(span -> assertThat(source.fields().get("supportContent")).contains(span.text()));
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
        PolicySource source = source("supportContent", "월세를 매달 20만 원까지 지원해요");

        ExampleContent content = MockExplanations.examples(source, List.of("2인 가구", "중위소득 51~75%"));

        assertThat(content.examples()).hasSize(2);
        assertThat(content.examples().getFirst()).startsWith("2인 가구, 중위소득 51~75%");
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
