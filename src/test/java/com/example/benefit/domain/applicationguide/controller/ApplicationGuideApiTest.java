package com.example.benefit.domain.applicationguide.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
                .andExpect(jsonPath("$.data.notice").value(nullValue()))
                .andExpect(jsonPath("$.data.nextAction.title").value("1월 7일(목) 18시까지 신청할 수 있어요"))
                .andExpect(jsonPath("$.data.nextAction.steps", hasSize(3)))
                .andExpect(jsonPath("$.data.nextAction.steps[0].title").value("1월 7일(목) 18시까지 학생 신청"))
                .andExpect(jsonPath("$.data.nextAction.steps[0].description").value("한국장학재단"))
                .andExpect(jsonPath("$.data.nextAction.steps[1].title").value("1월 14일(목) 18시까지 서류 제출·가구원 정보제공 동의"))
                .andExpect(jsonPath("$.data.nextAction.steps[1].description").value(nullValue()))
                .andExpect(jsonPath("$.data.nextAction.steps[2].title").value("소득·재산 조사"));
    }

    @Test
    void 로그인_회원의_다음_할_일은_지금_판정_상태로_요약한다() throws Exception {
        long policyId = insertPolicy("국가장학금 (예시)", "한국장학재단",
                LocalDateTime.of(2026, 11, 24, 9, 0), LocalDateTime.of(2027, 1, 7, 18, 0));
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, group_no, group_logic, condition_name, condition_type,
                            profile_field, rule_operator, rule_value, unit, criterion_text, source_excerpt, source_url,
                            rule_status, rule_version, recheck_required)
                        VALUES (:policyId, 1, 'AND', '학자금 지원구간', 'CORE', 'kosafBracket', 'LTE', 'RA', NULL,
                            '학자금 지원구간 라구간 이하', '원문', 'https://www.kosaf.go.kr', 'APPROVED', 1, FALSE)
                        """)
                .param("policyId", policyId)
                .update();

        mockMvc.perform(get("/api/v1/policies/{policyId}/application-guide", policyId).with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nextAction.title").value("학자금 지원구간만 확인되면 신청할 수 있어요"))
                .andExpect(jsonPath("$.data.nextAction.steps[0].title").value("1월 7일(목) 18시까지 신청"))
                .andExpect(jsonPath("$.data.nextAction.steps[0].description").value("한국장학재단"));
        getGuide(policyId)
                .andExpect(jsonPath("$.data.nextAction.title").value("1월 7일(목) 18시까지 신청할 수 있어요"));
    }

    @Test
    void 신청_기간이_끝났거나_시작_전이면_다음_할_일도_그에_맞춘다() throws Exception {
        long closed = insertPolicy("끝난 정책 (예시)", "OO시청", LocalDateTime.of(2026, 11, 1, 9, 0),
                LocalDateTime.of(2026, 12, 1, 18, 0));
        long upcoming = insertPolicy("예정 정책 (예시)", "OO시청", LocalDateTime.of(2027, 1, 4, 9, 0),
                LocalDateTime.of(2027, 1, 29, 23, 59));

        getGuide(closed)
                .andExpect(jsonPath("$.data.nextAction.title").value("이번 신청 기간은 끝났어요"))
                .andExpect(jsonPath("$.data.nextAction.steps", hasSize(0)));
        getGuide(upcoming)
                .andExpect(jsonPath("$.data.nextAction.title").value("1월 4일(월) 9시부터 신청할 수 있어요"))
                .andExpect(jsonPath("$.data.nextAction.steps[0].title").value("1월 4일(월) 9시부터 신청 시작 · 1월 29일(금)까지"))
                .andExpect(jsonPath("$.data.nextAction.steps[0].description").value("OO시청"));
    }

    @Test
    void 시각_없이_날짜만_있는_마감은_그날_끝까지로_본다() throws Exception {
        long policyId = insertPolicy("오늘 마감 정책 (예시)", "OO시청", LocalDateTime.of(2026, 12, 1, 0, 0),
                LocalDateTime.of(2026, 12, 17, 0, 0));

        getGuide(policyId)
                .andExpect(jsonPath("$.data.schedules[0].start").value("2026-12-01T00:00:00+09:00"))
                .andExpect(jsonPath("$.data.schedules[0].end").value("2026-12-17T23:59:59+09:00"))
                .andExpect(jsonPath("$.data.nextAction.title").value("12월 17일(목)까지 신청할 수 있어요"));

        insertSchedule(policyId, "DOCUMENT", "서류 제출", null, LocalDateTime.of(2026, 12, 17, 0, 0), 1);
        getGuide(policyId)
                .andExpect(jsonPath("$.data.schedules[0].end").value("2026-12-17T23:59:59+09:00"))
                .andExpect(jsonPath("$.data.nextAction.steps[0].title").value("12월 17일(목)까지 서류 제출"));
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
                .andExpect(jsonPath("$.data.notice").value("공식 공고 확인 필요"))
                .andExpect(jsonPath("$.data.nextAction.title").value("신청 기간은 공고에서 확인해 주세요"))
                .andExpect(jsonPath("$.data.nextAction.steps", hasSize(0)));
    }

    @Test
    void 허용_도메인이_아닌_신청_링크는_allowed_false() throws Exception {
        long policyId = insertPolicy("외부 링크 정책 (예시)");
        insertGuide(policyId, "https://example.com/apply", true, null, null);

        getGuide(policyId)
                .andExpect(jsonPath("$.data.officialSite.allowed").value(false));
    }

    /** 정부24는 go.kr이 아니라 gov.kr이라 따로 허용해야 한다. 이름만 비슷한 주소는 허용하지 않는다. */
    @ParameterizedTest
    @CsvSource({"https://www.gov.kr/portal/rcvfvrSvc/dtlEx/1, true", "https://www.gov.kr.example.com/apply, false",
            "https://fakegov.kr/apply, false"})
    void 정부24_신청_링크도_공식_사이트로_본다(String applyUrl, boolean allowed) throws Exception {
        long policyId = insertPolicy("정부24 신청 정책 (예시)");
        insertGuide(policyId, applyUrl, true, null, null);

        getGuide(policyId)
                .andExpect(jsonPath("$.data.officialSite.url").value(applyUrl))
                .andExpect(jsonPath("$.data.officialSite.allowed").value(allowed));
    }

    @Test
    void 웹_주소가_아닌_신청_링크는_보여주지_않는다() throws Exception {
        long policyId = insertPolicy("잘못된 링크 정책 (예시)");
        insertGuide(policyId, "javascript:alert(1)", true, null, null);

        getGuide(policyId).andExpect(jsonPath("$.data.officialSite").value(nullValue()));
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

        saveSteps(policyId, """
                {"steps": [{"no": 1, "text": "신청서 작성", "sourceUrl": "javascript:alert(1)"}], "verified": true}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("steps[0].sourceUrl"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("FORMAT"));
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
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void 운영자는_사용자에게_숨긴_초안도_단계_번호와_출처까지_본다() throws Exception {
        long policyId = insertPolicy("초안 있는 정책 (예시)");
        saveSteps(policyId, STEPS_BODY.replace("\"verified\": true", "\"verified\": false"))
                .andExpect(status().isOk());

        getSavedSteps(policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyId").value(policyId))
                .andExpect(jsonPath("$.data.verified").value(false))
                .andExpect(jsonPath("$.data.steps", hasSize(2)))
                .andExpect(jsonPath("$.data.steps[0].no").value(1))
                .andExpect(jsonPath("$.data.steps[0].text").value("한국장학재단 누리집에서 신청서 작성"))
                .andExpect(jsonPath("$.data.steps[0].sourceUrl").value("https://www.kosaf.go.kr"))
                .andExpect(jsonPath("$.data.steps[1].no").value(2))
                .andExpect(jsonPath("$.data.afterApply", contains("소득·재산 조사", "심사 결과 확인")))
                .andExpect(jsonPath("$.data.updatedAt").value("2026-12-17T10:00:00+09:00"));
    }

    @Test
    void 저장한_단계가_없으면_빈_초안이고_없는_정책은_404() throws Exception {
        long collectedOnly = insertPolicy("수집만 된 정책 (예시)");
        insertGuide(collectedOnly, null, null, null, "원문 신청 방법");

        for (long policyId : new long[]{insertPolicy("신청 안내 없는 정책 (예시)"), collectedOnly}) {
            getSavedSteps(policyId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.steps", hasSize(0)))
                    .andExpect(jsonPath("$.data.afterApply", hasSize(0)))
                    .andExpect(jsonPath("$.data.verified").value(false))
                    .andExpect(jsonPath("$.data.updatedAt").value(nullValue()));
        }

        getSavedSteps(999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"));
    }

    @Test
    void 저장된_단계_조회는_운영자만_부를_수_있다() throws Exception {
        long policyId = insertPolicy("조회 권한 확인 정책 (예시)");

        mockMvc.perform(get("/api/v1/admin/policies/{policyId}/application-steps", policyId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/policies/{policyId}/application-steps", policyId).with(member(7L)))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions getSavedSteps(long policyId) throws Exception {
        return mockMvc.perform(get("/api/v1/admin/policies/{policyId}/application-steps", policyId).with(editor()));
    }

    @Test
    void 신청_단계를_저장한_운영자가_감사_로그에_남는다() throws Exception {
        long policyId = insertPolicy("국가장학금 (예시)");

        saveSteps(policyId, STEPS_BODY).andExpect(status().isOk());

        assertThat(jdbcClient.sql("""
                        SELECT actor, detail FROM audit_logs
                        WHERE action = 'APPLICATION_STEPS_SAVED' AND target_type = 'POLICY' AND target_id = :id
                        """).param("id", String.valueOf(policyId)).query().listOfRows())
                .singleElement().satisfies(log -> assertThat(log)
                        .containsEntry("actor", "operator-1").containsEntry("detail", "steps=2, verified=true"));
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
