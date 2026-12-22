package com.example.benefit.domain.income.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class IncomeRatioApiTest extends ApiTestSupport {

    @Test
    void 정확한_금액이면_올해_기준과_고시된_다음_연도_기준_비율을_함께_준다() throws Exception {
        calculate("""
                {"householdSize": 4, "monthlyIncome": {"mode": "AMOUNT", "amount": 3200000}, "year": null}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results", hasSize(2)))
                .andExpect(jsonPath("$.data.results[0].year").value(2026))
                .andExpect(jsonPath("$.data.results[0].effectiveFrom").value("2026-01-01"))
                .andExpect(jsonPath("$.data.results[0].householdSize").value(4))
                .andExpect(jsonPath("$.data.results[0].medianIncome").value(6494738))
                .andExpect(jsonPath("$.data.results[0].appliedIncome").value(3200000))
                .andExpect(jsonPath("$.data.results[0].ratio").value(49.3))
                .andExpect(jsonPath("$.data.results[0].bandPercent").value(50))
                .andExpect(jsonPath("$.data.results[0].bandLabel").value("50% 이하"))
                .andExpect(jsonPath("$.data.results[0].ratioMin").value(nullValue()))
                .andExpect(jsonPath("$.data.results[0].ratioMax").value(nullValue()))
                .andExpect(jsonPath("$.data.results[0].jaBracket").value("UNDER_50"))
                .andExpect(jsonPath("$.data.results[0].jaBracketLabel").value("0~50%"))
                .andExpect(jsonPath("$.data.results[0].current").value(true))
                .andExpect(jsonPath("$.data.results[1].year").value(2027))
                .andExpect(jsonPath("$.data.results[1].effectiveFrom").value("2027-01-01"))
                .andExpect(jsonPath("$.data.results[1].medianIncome").value(6929885))
                .andExpect(jsonPath("$.data.results[1].ratio").value(46.2))
                .andExpect(jsonPath("$.data.results[1].current").value(false))
                .andExpect(jsonPath("$.data.notice").value(startsWith("이 값은 단순 월소득 기준이에요.")))
                .andExpect(jsonPath("$.data.yearChangeNotice").value("2027년 1월부터 기준이 바뀌어요"))
                .andExpect(jsonPath("$.data.source.name").value("보건복지부 기준 중위소득 고시"))
                .andExpect(jsonPath("$.data.source.url").value("https://www.mohw.go.kr"));
    }

    @Test
    void 구간으로_입력하면_가운데_값으로_비율을_내고_범위도_주며_두_구간에_걸치면_중위소득_구간은_null이다() throws Exception {
        calculate("""
                {"householdSize": 4, "monthlyIncome": {"mode": "RANGE", "min": 3000000, "max": 3500000}}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results[0].appliedIncome").value(3250000))
                .andExpect(jsonPath("$.data.results[0].ratio").value(50.0))
                .andExpect(jsonPath("$.data.results[0].bandLabel").value("60% 이하"))
                .andExpect(jsonPath("$.data.results[0].ratioMin").value(46.2))
                .andExpect(jsonPath("$.data.results[0].ratioMax").value(53.9))
                .andExpect(jsonPath("$.data.results[0].jaBracket").value(nullValue()))
                .andExpect(jsonPath("$.data.results[0].jaBracketLabel").value(nullValue()));
    }

    @Test
    void 구간이_한_중위소득_구간_안에_있으면_그_구간을_준다() throws Exception {
        calculate("""
                {"householdSize": 1, "monthlyIncome": {"mode": "RANGE", "min": 1500000, "max": 1800000}, "year": 2026}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results[0].year").value(2026))
                .andExpect(jsonPath("$.data.results[0].ratio").value(64.3))
                .andExpect(jsonPath("$.data.results[0].bandPercent").value(70))
                .andExpect(jsonPath("$.data.results[0].ratioMin").value(58.5))
                .andExpect(jsonPath("$.data.results[0].ratioMax").value(70.2))
                .andExpect(jsonPath("$.data.results[0].jaBracket").value("FROM_51_TO_75"))
                .andExpect(jsonPath("$.data.results[0].jaBracketLabel").value("51~75%"));
    }

    @Test
    void 기준_연도를_주면_그_연도를_맨_앞에_두고_다른_연도도_함께_주며_예고는_없다() throws Exception {
        calculate("""
                {"householdSize": 4, "monthlyIncome": {"mode": "AMOUNT", "amount": 3200000}, "year": 2027}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results", hasSize(2)))
                .andExpect(jsonPath("$.data.results[0].year").value(2027))
                .andExpect(jsonPath("$.data.results[0].ratio").value(46.2))
                .andExpect(jsonPath("$.data.results[0].current").value(false))
                .andExpect(jsonPath("$.data.results[1].year").value(2026))
                .andExpect(jsonPath("$.data.results[1].ratio").value(49.3))
                .andExpect(jsonPath("$.data.yearChangeNotice").value(nullValue()));
    }

    @Test
    void 상한_없는_구간은_하한으로_계산하고_상한_비율은_null이다() throws Exception {
        calculate("""
                {"householdSize": 4, "monthlyIncome": {"mode": "RANGE", "min": 10000000}}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results[0].appliedIncome").value(10000000))
                .andExpect(jsonPath("$.data.results[0].ratio").value(154.0))
                .andExpect(jsonPath("$.data.results[0].ratioMin").value(154.0))
                .andExpect(jsonPath("$.data.results[0].ratioMax").value(nullValue()))
                .andExpect(jsonPath("$.data.results[0].bandLabel").value("180% 이하"))
                .andExpect(jsonPath("$.data.results[0].jaBracket").value(nullValue()));
        calculate("""
                {"householdSize": 1, "monthlyIncome": {"mode": "AMOUNT", "amount": 6000000}, "year": 2026}
                """)
                .andExpect(jsonPath("$.data.results[0].bandPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.results[0].bandLabel").value("200% 초과"));
    }

    @Test
    void 가구원_수가_범위_밖이면_400() throws Exception {
        calculate("""
                {"householdSize": 11, "monthlyIncome": {"mode": "AMOUNT", "amount": 3200000}}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("householdSize"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("RANGE"))
                .andExpect(jsonPath("$.error.fieldErrors[0].message").value("가구원 수는 1~10명으로 입력해 주세요"));
    }

    @Test
    void 음수_소득이면_400_NEGATIVE_INCOME() throws Exception {
        calculate("""
                {"householdSize": 2, "monthlyIncome": {"mode": "RANGE", "min": -1, "max": 100}}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("NEGATIVE_INCOME"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("monthlyIncome.min"));
    }

    @Test
    void 모름이나_응답_안_함은_계산할_수_없어_400() throws Exception {
        calculate("""
                {"householdSize": 2, "monthlyIncome": {"mode": "UNKNOWN"}}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("monthlyIncome.mode"));
    }

    @Test
    void 금액_모드인데_금액이_없거나_구간_상한이_하한보다_작으면_400() throws Exception {
        calculate("""
                {"householdSize": 2, "monthlyIncome": {"mode": "AMOUNT"}}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("monthlyIncome.amount"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("REQUIRED"));

        calculate("""
                {"householdSize": 2, "monthlyIncome": {"mode": "RANGE", "min": 300, "max": 200}}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("monthlyIncome.max"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("RANGE"));
    }

    @Test
    void 소득이나_가구원_수가_빠지면_400() throws Exception {
        calculate("""
                {"householdSize": 2}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("monthlyIncome"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("REQUIRED"));
    }

    @Test
    void 그_가구원_수의_기준값이_등록되지_않았으면_500_REFERENCE_VALUE_NOT_FOUND() throws Exception {
        calculate("""
                {"householdSize": 8, "monthlyIncome": {"mode": "AMOUNT", "amount": 3200000}}
                """)
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("REFERENCE_VALUE_NOT_FOUND"));

        calculate("""
                {"householdSize": 4, "monthlyIncome": {"mode": "AMOUNT", "amount": 3200000}, "year": 2019}
                """)
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("REFERENCE_VALUE_NOT_FOUND"));
    }

    @Test
    void 내_소득_비율은_프로필의_가구원_수와_소득으로_계산한다() throws Exception {
        given(memberProfileReader.read(7L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), 4, AmountAnswer.exact(3_200_000))));

        mockMvc.perform(get("/api/v1/me/income/ratio").with(member(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results", hasSize(2)))
                .andExpect(jsonPath("$.data.results[0].ratio").value(49.3))
                .andExpect(jsonPath("$.data.results[1].ratio").value(46.2))
                .andExpect(jsonPath("$.data.yearChangeNotice").value("2027년 1월부터 기준이 바뀌어요"));
    }

    @Test
    void 내_소득이_없거나_모름이면_422_INCOME_NOT_ENTERED() throws Exception {
        given(memberProfileReader.read(7L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of(), 4, AmountAnswer.of(AmountAnswer.Mode.UNKNOWN))));
        mockMvc.perform(get("/api/v1/me/income/ratio").with(member(7L)))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.code").value("INCOME_NOT_ENTERED"));

        given(memberProfileReader.read(8L)).willReturn(Optional.empty());
        mockMvc.perform(get("/api/v1/me/income/ratio").with(member(8L)))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.code").value("INCOME_NOT_ENTERED"));
    }

    @Test
    void 내_소득_비율은_로그인이_필요하다() throws Exception {
        mockMvc.perform(get("/api/v1/me/income/ratio"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    private ResultActions calculate(String body) throws Exception {
        return mockMvc.perform(post("/api/v1/income/ratio")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
