package com.example.benefit.onboarding;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** 화면이 부르는 순서대로 상황 입력을 확인한다: 질문 조회(API-013) → 단계 저장(API-016). */
class OnboardingApiTest extends ApiTestSupport {

    private static final String GRADE = "$.data.steps[*].questions[?(@.key == 'grade')]";
    private static final String DISABILITY = "$.data.steps[*].questions[?(@.key == 'disability')]";

    @Test
    void 조건부_질문은_보여_줄_조건을_함께_준다() throws Exception {
        mockMvc.perform(get("/api/v1/onboarding/questions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(GRADE + ".showIf.field").value("enrollmentStatus"))
                .andExpect(jsonPath(GRADE + ".showIf.in[*]", hasSize(3)))
                .andExpect(jsonPath("$.data.steps[*].questions[?(@.showIf != null)]", hasSize(4)));
    }

    @Test
    void 동의하지_않은_회원은_민감_질문의_답을_응답_안_함으로_바꿔_저장할_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/onboarding/questions"))
                .andExpect(jsonPath(DISABILITY + ".sensitive").value(true))
                .andExpect(jsonPath(DISABILITY + ".options[?(@.value == 'DECLINED')].label").value("응답 안 함"));

        save("true")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SENSITIVE_CONSENT_REQUIRED"))
                .andExpect(jsonPath("$.error.fieldErrors[0].message").value(containsString("응답 안 함")));
        save("DECLINED").andExpect(status().isOk());
    }

    private ResultActions save(String disability) throws Exception {
        return mockMvc.perform(put("/api/v1/me/onboarding/steps/OTHER").with(member(1L))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"answers\":{\"maritalStatus\":\"SINGLE\",\"disability\":\"" + disability + "\"}}"));
    }
}
