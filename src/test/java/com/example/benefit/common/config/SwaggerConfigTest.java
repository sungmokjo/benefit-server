package com.example.benefit.common.config;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.not;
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
                .andExpect(jsonPath("$.paths['/api/v1/policies/{policyId}/ai-summary'].get.responses.200.content..['$ref']",
                        hasItem("#/components/schemas/ApiResponseAiSummaryResponse")))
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
    void 태그를_달지_않은_컨트롤러도_한국어_이름으로_묶고_설명은_그대로_둔다() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/me/favorites'].get.tags[0]").value("관심 정책"))
                .andExpect(jsonPath("$.paths['/api/v1/auth/token/refresh'].post.tags[0]").value("로그인·인증"))
                .andExpect(jsonPath("$.paths['/api/v1/admin/inquiries'].get.tags[0]").value("운영자 - 1:1 문의"))
                .andExpect(jsonPath("$.tags[?(@.name == '회원 탈퇴')].description", hasItem(containsString("API-026"))))
                .andExpect(jsonPath("$.tags[*].name", everyItem(not(in(SwaggerConfig.KOREAN_TAG_NAMES.keySet())))))
                .andExpect(jsonPath("$.paths..tags[*]", everyItem(not(in(SwaggerConfig.KOREAN_TAG_NAMES.keySet())))));
    }

    @Test
    void Swagger_UI_화면을_연다() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
