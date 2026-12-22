package com.example.benefit.common.config;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SwaggerConfigTest extends ApiTestSupport {

    @Test
    void API_문서에_로그인_방법과_javadoc_설명을_싣고_로그인_회원_ID는_파라미터로_보이지_않는다() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("혜택바로 API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.devMemberId.name").value("X-Member-Id"))
                .andExpect(jsonPath("$.paths['/api/v1/me/segments'].get.tags[0]").value("생활 상황 분류"))
                .andExpect(jsonPath("$.paths['/api/v1/me/segments'].get.summary").value("API-027 생활 상황 분류 결과 (회원)"))
                .andExpect(jsonPath("$.paths['/api/v1/me/segments'].get.parameters").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/me/duplicate-analysis'].get.parameters[0].name").value("policyIds"))
                .andExpect(jsonPath("$.paths['/api/v1/me/duplicate-analysis'].get.parameters[0].description",
                        containsString("최대 20개")));
    }

    @Test
    void 여러_DTO_안의_같은_이름_record는_바깥_클래스_이름을_붙여_따로_둔다() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas['ComparisonResponse.Row'].properties.values").exists())
                .andExpect(jsonPath("$.components.schemas['MedianIncomeTableResponse.Row']").exists())
                .andExpect(jsonPath("$.components.schemas['ComparisonResponse.Value'].properties.highlight.description",
                        containsString("눈에 띄게")))
                .andExpect(jsonPath("$.components.schemas.ComparisonResponse.type").value("object"))
                .andExpect(jsonPath("$.components.schemas.ComparisonResponse.properties.factSentences.description",
                        containsString("원문 값만으로 만든 사실 문장")));
    }

    @Test
    void Swagger_UI_화면을_연다() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
