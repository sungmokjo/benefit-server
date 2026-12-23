package com.example.benefit.domain.applicationguide.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** 수집한 정책(DAT-01)의 신청 안내(API-041). 정책 상세 화면은 신청 링크·방법·신청처·문의처를 이 응답에서 읽는다. */
class CollectedApplicationGuideApiTest extends ApiTestSupport {

    @Test
    void 등록된_안내가_없으면_수집한_신청_링크_방법_신청처_문의처를_보여준다() throws Exception {
        long policyId = insertCollectedPolicy("https://www.bokjiro.go.kr/apply");

        getGuide(policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.officialSite.url").value("https://www.bokjiro.go.kr/apply"))
                .andExpect(jsonPath("$.data.officialSite.allowed").value(true))
                .andExpect(jsonPath("$.data.officialSite.healthy").value(nullValue()))
                .andExpect(jsonPath("$.data.officialSite.lastCheckedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.onlineAvailable").value(true))
                .andExpect(jsonPath("$.data.offlineAvailable").value(nullValue()))
                .andExpect(jsonPath("$.data.agency.name").value("관할 주민센터"))
                .andExpect(jsonPath("$.data.agency.contact").value("보건복지상담센터 129"))
                .andExpect(jsonPath("$.data.rawApplyMethod").value("복지로 또는 주민센터"))
                .andExpect(jsonPath("$.data.steps.verified").value(false))
                .andExpect(jsonPath("$.data.notice").value(nullValue()));
    }

    @Test
    void 정부24_신청_링크도_공식_링크다() throws Exception {
        getGuide(insertCollectedPolicy("https://www.gov.kr/portal/service/serviceInfo/1"))
                .andExpect(jsonPath("$.data.officialSite.allowed").value(true));
    }

    @Test
    void 수집한_링크가_공식_도메인이_아니면_allowed_false() throws Exception {
        getGuide(insertCollectedPolicy("https://example.com/apply"))
                .andExpect(jsonPath("$.data.officialSite.allowed").value(false));
    }

    @Test
    void 온라인_신청_링크를_수집하지_못했으면_링크_없이_원문_방법만_보여준다() throws Exception {
        getGuide(insertCollectedPolicy(null))
                .andExpect(jsonPath("$.data.officialSite").value(nullValue()))
                .andExpect(jsonPath("$.data.onlineAvailable").value(nullValue()))
                .andExpect(jsonPath("$.data.rawApplyMethod").value("복지로 또는 주민센터"));
    }

    @Test
    void 운영자가_단계만_등록한_정책은_단계와_함께_수집한_링크와_문의처를_보여준다() throws Exception {
        long policyId = insertCollectedPolicy("https://www.bokjiro.go.kr/apply");
        mockMvc.perform(put("/api/v1/admin/policies/{policyId}/application-steps", policyId).with(editor())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"steps": [{"no": 1, "text": "복지로에서 신청서 작성", "sourceUrl": "https://www.bokjiro.go.kr"}],
                                 "afterApply": ["소득 조사"], "verified": true}
                                """))
                .andExpect(status().isOk());

        getGuide(policyId)
                .andExpect(jsonPath("$.data.steps.items", hasSize(1)))
                .andExpect(jsonPath("$.data.afterApply", hasSize(1)))
                .andExpect(jsonPath("$.data.rawApplyMethod").value(nullValue()))
                .andExpect(jsonPath("$.data.officialSite.url").value("https://www.bokjiro.go.kr/apply"))
                .andExpect(jsonPath("$.data.agency.contact").value("보건복지상담센터 129"));

        // 화면에 보여주려고 채운 값은 등록된 안내에 저장되지 않는다
        assertThat(guideRow(policyId)).containsEntry("apply_url", null).containsEntry("agency_contact", null)
                .containsEntry("raw_apply_method", null);
    }

    @Test
    void 등록된_안내에_있는_값은_수집한_값보다_먼저_보여준다() throws Exception {
        long policyId = insertCollectedPolicy("https://www.bokjiro.go.kr/apply");
        jdbcClient.sql("""
                        INSERT INTO policy_application_guides (policy_id, online_available, offline_available, apply_url,
                            apply_url_healthy, apply_url_checked_at, agency_name, agency_contact, agency_homepage_url,
                            raw_apply_method, steps_verified)
                        VALUES (:policyId, FALSE, TRUE, 'https://www.kosaf.go.kr', FALSE, TIMESTAMP '2026-12-14 04:00:00',
                            '한국장학재단', '1599-2000', 'https://www.kosaf.go.kr/home', '방문 신청', FALSE)
                        """)
                .param("policyId", policyId)
                .update();

        getGuide(policyId)
                .andExpect(jsonPath("$.data.officialSite.url").value("https://www.kosaf.go.kr"))
                .andExpect(jsonPath("$.data.officialSite.healthy").value(false))
                .andExpect(jsonPath("$.data.officialSite.lastCheckedAt").value("2026-12-14T04:00:00+09:00"))
                .andExpect(jsonPath("$.data.officialSite.fallbackUrl").value("https://www.kosaf.go.kr/home"))
                .andExpect(jsonPath("$.data.onlineAvailable").value(false))
                .andExpect(jsonPath("$.data.offlineAvailable").value(true))
                .andExpect(jsonPath("$.data.agency.name").value("한국장학재단"))
                .andExpect(jsonPath("$.data.agency.contact").value("1599-2000"))
                .andExpect(jsonPath("$.data.rawApplyMethod").value("방문 신청"));
    }

    private ResultActions getGuide(long policyId) throws Exception {
        return mockMvc.perform(get("/api/v1/policies/{policyId}/application-guide", policyId));
    }

    private long insertCollectedPolicy(String applyUrl) {
        long policyId = insertPolicy("청년 월세 지원 (예시)", "국토교통부", null, null);
        jdbcClient.sql("""
                        UPDATE policies SET source = 'GOV24', source_policy_id = :sourceId, apply_url = :applyUrl,
                            apply_method_text = '복지로 또는 주민센터', apply_place_text = '관할 주민센터',
                            contact_text = '보건복지상담센터 129'
                         WHERE id = :id
                        """)
                .param("sourceId", "A" + policyId)
                .param("applyUrl", applyUrl)
                .param("id", policyId)
                .update();
        return policyId;
    }

    private Map<String, Object> guideRow(long policyId) {
        return jdbcClient.sql("SELECT apply_url, agency_contact, raw_apply_method FROM policy_application_guides WHERE policy_id = :id")
                .param("id", policyId)
                .query().singleRow();
    }
}
