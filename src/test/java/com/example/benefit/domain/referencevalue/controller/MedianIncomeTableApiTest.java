package com.example.benefit.domain.referencevalue.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

class MedianIncomeTableApiTest extends ApiTestSupport {

    @Test
    void 기본은_적용_중인_연도와_고시된_다음_연도의_가구원_수별_기준이다() throws Exception {
        mockMvc.perform(get("/api/v1/reference-values/median-income"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.years", hasSize(2)))
                .andExpect(jsonPath("$.data.years[0].year").value(2026))
                .andExpect(jsonPath("$.data.years[0].effectiveFrom").value("2026-01-01"))
                .andExpect(jsonPath("$.data.years[0].rows", hasSize(7)))
                .andExpect(jsonPath("$.data.years[0].rows[0].householdSize").value(1))
                .andExpect(jsonPath("$.data.years[0].rows[0].amount").value(2564238))
                .andExpect(jsonPath("$.data.years[0].rows[0].halfAmount").value(1282119))
                .andExpect(jsonPath("$.data.years[1].rows[1].amount").value(4480645))
                .andExpect(jsonPath("$.data.years[1].rows[1].halfAmount").value(2240322))
                .andExpect(jsonPath("$.data.years[0].rows[3].amount").value(6494738))
                .andExpect(jsonPath("$.data.years[1].year").value(2027))
                .andExpect(jsonPath("$.data.years[1].rows[6].householdSize").value(7))
                .andExpect(jsonPath("$.data.years[1].rows[6].amount").value(10152665))
                .andExpect(jsonPath("$.data.source.name").value("보건복지부 기준 중위소득 고시"))
                .andExpect(jsonPath("$.data.source.url").value("https://www.mohw.go.kr"));
    }

    @Test
    void 연도를_고르면_등록된_연도만_준다() throws Exception {
        mockMvc.perform(get("/api/v1/reference-values/median-income").param("years", "2027, 2030"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.years", hasSize(1)))
                .andExpect(jsonPath("$.data.years[0].year").value(2027));
    }

    @Test
    void 연도_형식이_틀리면_400() throws Exception {
        mockMvc.perform(get("/api/v1/reference-values/median-income").param("years", "2026,abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("years"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("FORMAT"));
    }
}
