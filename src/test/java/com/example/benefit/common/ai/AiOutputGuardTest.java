package com.example.benefit.common.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AiOutputGuardTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "무주택 청년이 대상입니다.",
            "청년은 지원 대상자입니다.",
            "신청하면 무조건 드려요.",
            "신청하면 확정돼요.",
            "월세를 매달 받을 수 있어요.",
            "누구나 받으실 수 있습니다.",
            "청년은 지원금을 받을 수 있다.",
            "소득이 적은 청년이라면 해당될 수 있어요. 지원금은 매달 받을 수 있어요."
    })
    void 자격을_단정하는_문장은_걸러낸다(String text) {
        assertThat(violationsOf(text)).singleElement().asString().startsWith("글: 단정 표현 '");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "부모와 따로 사는 무주택 청년이 대상이에요.",
            "조건에 맞으면 월세를 매달 받을 수 있어요.",
            "집이 없는 경우 지원받을 수 있어요.",
            "내가 받을 수 있는지 원문에서 확인하세요.",
            "받을 수 있는 금액은 소득에 따라 달라요.",
            "소득이 많으면 받을 수 없어요.",
            "신청 기간이 확정되면 다시 알려 줘요."
    })
    void 조건을_붙이거나_단정하지_않는_문장은_통과한다(String text) {
        assertThat(violationsOf(text)).isEmpty();
    }

    @Test
    void 원문이나_기준값에_없는_숫자를_찾는다() {
        AiOutputGuard guard = AiOutputGuard.against(List.of("월 최대 20만 원, 2026.12.31까지"), List.of(2_564_238L));

        assertThat(guard.checkText("글", "매달 200,000원을 12월 31일까지 신청해요. 기준은 2,564,238원이에요.").violations()).isEmpty();
        assertThat(guard.checkText("글", "매달 25만 원을 도와줘요.").violations()).containsExactly("글: 원문·기준값에 없는 숫자 250000");
        assertThat(AiOutputGuard.against(List.of(), List.of(2_564_238L)).checkText("글", "기준은 약 256만 원이에요.").violations())
                .as("어림하거나 단위를 바꾼 값도 쓰지 않는다").hasSize(1);
    }

    @Test
    void 다시_쓸_때는_무엇이_걸렸는지_알려_준다() {
        assertThat(AiOutputGuard.feedback(List.of())).isEmpty();
        assertThat(AiOutputGuard.feedback(List.of("글: 단정 표현 '무조건'", "주의사항은 3개 이하")))
                .contains("<rejected>", "- 글: 단정 표현 '무조건'\n- 주의사항은 3개 이하", "</rejected>");
    }

    private static List<String> violationsOf(String text) {
        return AiOutputGuard.against(List.of(), List.of()).checkText("글", text).violations();
    }
}
