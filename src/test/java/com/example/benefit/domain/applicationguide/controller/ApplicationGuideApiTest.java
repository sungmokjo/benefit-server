package com.example.benefit.domain.applicationguide.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class ApplicationGuideApiTest extends ApiTestSupport {

    private static final String STEPS_BODY = """
            {
              "steps": [
                {"no": 2, "text": "가구원 정보제공 동의", "sourceUrl": "https://www.kosaf.go.kr"},
                {"no": 1, "text": "한국장학재단 누리집에서 신청서 작성", "sourceUrl": "https://www.kosaf.go.kr"}
              ],
              "afterApply": ["소득·재산 조사", "심사 결과 확인"],
              "verified": true
            }
            """;

    @Test
    void 검수된_단계가_있으면_단계와_신청_후_과정을_주고_원문과_예시는_주지_않는다() throws Exception {
        long policyId = insertPolicy("국가장학금 (예시)", "한국장학재단",
                LocalDateTime.of(2026, 11, 24, 9, 0), LocalDateTime.of(2027, 1, 7, 18, 0));
        insertGuide(policyId, "https://www.kosaf.go.kr", true, null, "누리집에서 신청");
        insertSchedule(policyId, "STUDENT_APPLY", "학생 신청",
                LocalDateTime.of(2026, 11, 24, 9, 0), LocalDateTime.of(2027, 1, 7, 18, 0), 1);
        insertSchedule(policyId, "DOCUMENT_AND_CONSENT", "서류 제출·가구원 정보제공 동의",
                null, LocalDateTime.of(2027, 1, 14, 18, 0), 2);

        saveSteps(policyId, STEPS_BODY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyId").value(policyId))
                .andExpect(jsonPath("$.data.steps").value(2))
                .andExpect(jsonPath("$.data.verified").value(true));

        getGuide(policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.onlineAvailable").value(true))
                .andExpect(jsonPath("$.data.offlineAvailable").value(false))
                .andExpect(jsonPath("$.data.officialSite.url").value("https://www.kosaf.go.kr"))
                .andExpect(jsonPath("$.data.officialSite.allowed").value(true))
                .andExpect(jsonPath("$.data.officialSite.healthy").value(true))
                .andExpect(jsonPath("$.data.officialSite.lastCheckedAt").value("2026-12-14T04:00:00+09:00"))
                .andExpect(jsonPath("$.data.agency.name").value("한국장학재단"))
                .andExpect(jsonPath("$.data.agency.contact").value("1599-2000"))
                .andExpect(jsonPath("$.data.agency.byUserRegion").value(false))
                .andExpect(jsonPath("$.data.schedules", hasSize(2)))
                .andExpect(jsonPath("$.data.schedules[0].type").value("STUDENT_APPLY"))
                .andExpect(jsonPath("$.data.schedules[0].start").value("2026-11-24T09:00:00+09:00"))
                .andExpect(jsonPath("$.data.schedules[1].start").value(nullValue()))
                .andExpect(jsonPath("$.data.schedules[1].end").value("2027-01-14T18:00:00+09:00"))
                .andExpect(jsonPath("$.data.steps.verified").value(true))
                .andExpect(jsonPath("$.data.steps.items[0].no").value(1))
                .andExpect(jsonPath("$.data.steps.items[0].text").value("한국장학재단 누리집에서 신청서 작성"))
                .andExpect(jsonPath("$.data.steps.items[1].no").value(2))
                .andExpect(jsonPath("$.data.steps.items[1].sourceUrl").value("https://www.kosaf.go.kr"))
                .andExpect(jsonPath("$.data.rawApplyMethod").value(nullValue()))
                .andExpect(jsonPath("$.data.afterApply", contains("소득·재산 조사", "심사 결과 확인")))
                .andExpect(jsonPath("$.data.generalOrderExample").value(nullValue()))
                .andExpect(jsonPath("$.data.notice").value(nullValue()));
    }

    @Test
    void 검수본이_없으면_원문과_일반_순서_예시를_주고_일정은_정책_신청기간을_쓴다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원 (예시)", "국토교통부",
                LocalDateTime.of(2026, 12, 1, 9, 0), LocalDateTime.of(2027, 2, 28, 18, 0));
        insertGuide(policyId, "https://www.bokjiro.go.kr", null, null, "복지로 또는 주소지 행정복지센터에서 신청");

        getGuide(policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.steps.verified").value(false))
                .andExpect(jsonPath("$.data.steps.items", hasSize(0)))
                .andExpect(jsonPath("$.data.rawApplyMethod").value("복지로 또는 주소지 행정복지센터에서 신청"))
                .andExpect(jsonPath("$.data.afterApply", hasSize(0)))
                .andExpect(jsonPath("$.data.generalOrderExample.isExample").value(true))
                .andExpect(jsonPath("$.data.generalOrderExample.steps[0]").value("공식 사이트 접속"))
                .andExpect(jsonPath("$.data.officialSite.healthy").value(nullValue()))
                .andExpect(jsonPath("$.data.schedules", hasSize(1)))
                .andExpect(jsonPath("$.data.schedules[0].type").value("APPLY"))
                .andExpect(jsonPath("$.data.schedules[0].end").value("2027-02-28T18:00:00+09:00"))
                .andExpect(jsonPath("$.data.notice").value(nullValue()));
    }

    @Test
    void 검수하지_않은_초안은_사용자에게_보여주지_않는다() throws Exception {
        long policyId = insertPolicy("청년 교통비 환급 (예시)");
        insertGuide(policyId, null, null, null, "원문 신청 방법");

        saveSteps(policyId, STEPS_BODY.replace("\"verified\": true", "\"verified\": false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(false));

        getGuide(policyId)
                .andExpect(jsonPath("$.data.steps.verified").value(false))
                .andExpect(jsonPath("$.data.steps.items", hasSize(0)))
                .andExpect(jsonPath("$.data.rawApplyMethod").value("원문 신청 방법"));
    }

    @Test
    void 신청_방법_정보가_전혀_없으면_문의처와_공식_공고_확인_필요를_준다() throws Exception {
        long policyId = insertPolicy("정보 없는 정책 (예시)", "OO시청", null, null);

        getGuide(policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.onlineAvailable").value(nullValue()))
                .andExpect(jsonPath("$.data.officialSite").value(nullValue()))
                .andExpect(jsonPath("$.data.agency.name").value("OO시청"))
                .andExpect(jsonPath("$.data.schedules", hasSize(0)))
                .andExpect(jsonPath("$.data.notice").value("공식 공고 확인 필요"));
    }

    @Test
    void 허용_도메인이_아닌_신청_링크는_allowed_false() throws Exception {
        long policyId = insertPolicy("외부 링크 정책 (예시)");
        insertGuide(policyId, "https://example.com/apply", true, null, null);

        getGuide(policyId)
                .andExpect(jsonPath("$.data.officialSite.allowed").value(false));
    }

    @Test
    void 관할_기관_정책은_로그인_회원의_시군구_기관을_보여준다() throws Exception {
        long policyId = insertPolicy("주거급여 (예시)", "국토교통부", null, null);
        insertGuide(policyId, null, false, "SIGUNGU_OFFICE", null);
        jdbcClient.sql("""
                        INSERT INTO regional_agencies (agency_type, sigungu_code, name, contact, address)
                        VALUES ('SIGUNGU_OFFICE', '11110', '종로구청 복지정책과', '02-2148-1114', '서울특별시 종로구 삼봉로 43')
                        """)
                .update();
        given(memberProfileReader.read(7L)).willReturn(Optional.of(new MemberProfile("11110", Map.of())));

        mockMvc.perform(get("/api/v1/policies/{policyId}/application-guide", policyId).with(member(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.agency.name").value("종로구청 복지정책과"))
                .andExpect(jsonPath("$.data.agency.address").value("서울특별시 종로구 삼봉로 43"))
                .andExpect(jsonPath("$.data.agency.byUserRegion").value(true));

        getGuide(policyId)
                .andExpect(jsonPath("$.data.agency.name").value("한국장학재단"))
                .andExpect(jsonPath("$.data.agency.byUserRegion").value(false));
    }

    @Test
    void 없는_정책은_404_POLICY_NOT_FOUND() throws Exception {
        getGuide(999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("정책을 찾을 수 없어요"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void 단계_출처가_없으면_422_EVIDENCE_REQUIRED() throws Exception {
        long policyId = insertPolicy("출처 누락 정책 (예시)");

        saveSteps(policyId, """
                {"steps": [{"no": 1, "text": "신청서 작성", "sourceUrl": " "}], "verified": true}
                """)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.code").value("EVIDENCE_REQUIRED"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("steps[0].sourceUrl"));
    }

    @Test
    void 단계_번호가_겹치거나_내용이_비면_400() throws Exception {
        long policyId = insertPolicy("입력 오류 정책 (예시)");

        saveSteps(policyId, """
                {"steps": [
                  {"no": 1, "text": "a", "sourceUrl": "https://www.gov.kr"},
                  {"no": 1, "text": "b", "sourceUrl": "https://www.gov.kr"}
                ], "verified": true}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("steps[1].no"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("DUPLICATE"));

        saveSteps(policyId, """
                {"steps": [{"no": 1, "text": "", "sourceUrl": "https://www.gov.kr"}], "verified": true}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("steps[0].text"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("REQUIRED"));
    }

    @Test
    void 운영자_API는_운영자만_부를_수_있다() throws Exception {
        long policyId = insertPolicy("권한 확인 정책 (예시)");

        mockMvc.perform(put("/api/v1/admin/policies/{policyId}/application-steps", policyId)
                        .contentType(MediaType.APPLICATION_JSON).content(STEPS_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(put("/api/v1/admin/policies/{policyId}/application-steps", policyId)
                        .with(member(7L))
                        .contentType(MediaType.APPLICATION_JSON).content(STEPS_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    private ResultActions getGuide(long policyId) throws Exception {
        return mockMvc.perform(get("/api/v1/policies/{policyId}/application-guide", policyId));
    }

    private ResultActions saveSteps(long policyId, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/admin/policies/{policyId}/application-steps", policyId)
                .with(editor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void insertGuide(long policyId, String applyUrl, Boolean healthy, String regionalAgencyType,
                             String rawApplyMethod) {
        jdbcClient.sql("""
                        INSERT INTO policy_application_guides
                            (policy_id, online_available, offline_available, apply_url, apply_url_healthy,
                             apply_url_checked_at, agency_name, agency_contact, agency_homepage_url,
                             regional_agency_type, raw_apply_method)
                        VALUES (:policyId, TRUE, FALSE, :applyUrl, :healthy, :checkedAt, '한국장학재단', '1599-2000',
                                'https://www.kosaf.go.kr', :regionalAgencyType, :raw)
                        """)
                .param("policyId", policyId)
                .param("applyUrl", applyUrl)
                .param("healthy", healthy)
                .param("checkedAt", healthy == null ? null : LocalDateTime.of(2026, 12, 14, 4, 0))
                .param("regionalAgencyType", regionalAgencyType)
                .param("raw", rawApplyMethod)
                .update();
    }

    private void insertSchedule(long policyId, String type, String label, LocalDateTime start, LocalDateTime end,
                                int sortOrder) {
        jdbcClient.sql("""
                        INSERT INTO policy_schedules (policy_id, schedule_type, label, start_at, end_at, source_url, sort_order)
                        VALUES (:policyId, :type, :label, :start, :end, 'https://www.kosaf.go.kr', :sortOrder)
                        """)
                .param("policyId", policyId)
                .param("type", type)
                .param("label", label)
                .param("start", start)
                .param("end", end)
                .param("sortOrder", sortOrder)
                .update();
    }
}
