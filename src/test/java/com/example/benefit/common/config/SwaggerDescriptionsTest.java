package com.example.benefit.common.config;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 설명 파일(swagger/descriptions.yaml)과 접근 규칙으로 API 문서의 빈 곳을 채우는지 본다. */
class SwaggerDescriptionsTest extends ApiTestSupport {

    @Test
    void javadoc이_없는_API와_파라미터와_필드에_설명을_붙인다() throws Exception {
        docs()
                .andExpect(jsonPath("$.paths['/api/v1/me/schedules'].get.summary").value(containsString("API-051")))
                .andExpect(jsonPath("$.paths['/api/v1/me/schedules'].get.parameters[?(@.name == 'from')].description")
                        .value(hasItem(containsString("시작일"))))
                .andExpect(jsonPath("$.paths['/api/v1/policies'].get.parameters[?(@.name == 'page')].description")
                        .value(hasItem(containsString("0부터"))))
                .andExpect(jsonPath("$.components.schemas.PolicyCard.properties.dDay.description").value(containsString("마감")))
                .andExpect(jsonPath("$.components.schemas.PageMeta.properties.totalPages.description").isNotEmpty())
                // 이름이 같아도 뜻이 다른 필드는 DTO별 설명이 먼저다
                .andExpect(jsonPath("$.components.schemas['ApplicationGuideResponse.Schedule'].properties.start.description")
                        .value(containsString("시작")))
                .andExpect(jsonPath("$.components.schemas['GlossaryResponse.Term'].properties.start.description")
                        .value(containsString("위치")));
    }

    @Test
    void javadoc에_적힌_설명은_설명_파일보다_먼저다() throws Exception {
        docs()
                .andExpect(jsonPath("$.paths['/api/v1/me/eligibility/policies'].get.parameters[?(@.name == 'size')].description")
                        .value("한 번에 받을 개수(최대 50)"))
                .andExpect(jsonPath("$.components.schemas['ComparisonResponse.PolicyRef'].properties.status.description")
                        .value(containsString("지금 프로필로 다시 판정한 상태")));
    }

    @Test
    void 정해진_값만_받는_필드와_파라미터에는_값마다_뜻을_붙인다() throws Exception {
        docs()
                // 뜻이 코드의 label()에 있는 값
                .andExpect(jsonPath("$.components.schemas.ApplicationResponse.properties.status.description",
                        allOf(containsString("`PREPARING` 준비 중"), containsString("`PAID` 지급 완료"))))
                .andExpect(jsonPath("$.paths['/api/v1/me/benefits'].get.parameters[?(@.name == 'status')].description")
                        .value(hasItem(containsString("`LIKELY` 신청 가능성 높음"))))
                // 뜻이 설명 파일에 있는 값
                .andExpect(jsonPath("$.components.schemas.ExportStatusResponse.properties.status.description",
                        containsString("`READY` ")))
                // 값의 목록, 값을 키로 쓰는 표
                .andExpect(jsonPath("$.components.schemas.SegmentResponse.properties.categoryPriority.description",
                        containsString("`HOUSING` 주거")))
                .andExpect(jsonPath("$.components.schemas.EligibilitySummaryResponse.properties.counts.description",
                        containsString("`LIKELY` 신청 가능성 높음")))
                // 문서를 만들 때만 쓰는 표시는 남지 않는다
                .andExpect(content().string(not(containsString("x-enum-type"))));
    }

    @Test
    void 성공_응답은_컨트롤러가_실제로_주는_코드로_보인다() throws Exception {
        docs()
                .andExpect(jsonPath("$.paths['/api/v1/me/applications'].post.responses['201'].content").exists())
                .andExpect(jsonPath("$.paths['/api/v1/me/applications'].post.responses['200']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/me/profile'].patch.responses['202'].content").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['204'].content").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['200']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/me/applications'].get.responses['200']").exists());
    }

    @Test
    void 오류_응답은_코드와_문구와_공통_모양을_보여준다() throws Exception {
        docs()
                .andExpect(jsonPath("$.paths['/api/v1/policies/{policyId}'].get.responses['404'].description",
                        allOf(containsString("`POLICY_NOT_FOUND`"), containsString("정책을 찾을 수 없어요"))))
                .andExpect(jsonPath("$.paths['/api/v1/policies/{policyId}'].get.responses['404']"
                        + ".content['application/json'].schema.$ref").value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/v1/policies/{policyId}'].get.responses['404']"
                        + ".content['application/json'].examples.POLICY_NOT_FOUND.value.error.code").value("POLICY_NOT_FOUND"))
                .andExpect(jsonPath("$.components.schemas.ErrorResponse.properties.traceId.description").isNotEmpty())
                .andExpect(jsonPath("$.components.schemas['ErrorResponse.FieldError'].properties.reason.description").isNotEmpty())
                // 숫자·정해진 값·본문을 받으면 400, 받는 값이 없으면 400이 없다
                .andExpect(jsonPath("$.paths['/api/v1/policies/{policyId}'].get.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/me/inquiries'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/banners'].get.responses['400']").doesNotExist())
                // 401은 로그인이 필요한 API에만, 403은 운영자 API에
                .andExpect(jsonPath("$.paths['/api/v1/me/favorites'].get.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/notices'].get.responses['401']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/admin/inquiries'].get.responses['403'].description",
                        containsString("`FORBIDDEN`")));
    }

    @Test
    void 자물쇠는_로그인이_필요한_API에만_붙는다() throws Exception {
        docs()
                .andExpect(jsonPath("$.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/notices'].get.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/auth/social/{provider}'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/me/favorites'].get.security", hasSize(2)))
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.security", hasSize(2)))
                // 운영자 API는 X-Member-Id로 부를 수 없다
                .andExpect(jsonPath("$.paths['/api/v1/admin/inquiries'].get.security", hasSize(1)))
                .andExpect(jsonPath("$.paths['/api/v1/admin/inquiries'].get.security[0].bearerAuth").exists())
                // 로그인하지 않아도 되지만 로그인하면 더 보여주는 API: 빈 항목이 '없어도 된다'는 뜻
                .andExpect(jsonPath("$.paths['/api/v1/policies/{policyId}/documents'].get.security", hasSize(3)))
                .andExpect(jsonPath("$.paths['/api/v1/policies/{policyId}/documents'].get.security[0]").isEmpty());
    }

    @Test
    void 응답_형식은_JSON으로_보이고_파일_내려받기는_파일_형식으로_보인다() throws Exception {
        docs()
                .andExpect(jsonPath("$.paths['/api/v1/notices'].get.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/notices'].get.responses['200'].content['*/*']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/privacy/exports/{exportId}/download'].get.responses['200']"
                        + ".content['text/csv']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/privacy/exports/{exportId}/download'].get.responses['200'].description",
                        not(containsString("OK"))));
    }

    private ResultActions docs() throws Exception {
        return mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
