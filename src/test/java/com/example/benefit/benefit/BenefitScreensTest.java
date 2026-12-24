package com.example.benefit.benefit;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 홈·전체 정책·맞춤 혜택·분류 결과 화면이 기대하는 값을 서버가 주는지 본다. */
class BenefitScreensTest extends ApiTestSupport {

    private static final long MEMBER = 7L;

    private final LocalDate today = KstTime.today();

    @Test
    void 홈은_신청을_받고_있고_이레_안에_마감하는_정책을_마감_빠른_순으로_준다() throws Exception {
        long later = policy("칠 일 뒤", today.plusDays(7).atTime(18, 0));
        long lastDay = policy("오늘까지", today.atStartOfDay()); // 시각 없는 마감은 오늘 끝까지
        policy("팔 일 뒤", today.plusDays(8).atStartOfDay());
        policy("어제 마감", today.minusDays(1).atTime(18, 0));
        policy("마감일 없음", null);
        long upcoming = policy("아직 모집 전", today.plusDays(5).atTime(18, 0));
        jdbcClient.sql("UPDATE policies SET apply_start_at = ? WHERE id = ?")
                .params(today.plusDays(2).atStartOfDay(), upcoming).update();
        long alwaysOpen = policy("상시", today.plusDays(3).atTime(18, 0));
        jdbcClient.sql("UPDATE policies SET apply_always_open = TRUE WHERE id = ?").param(alwaysOpen).update();

        mockMvc.perform(get("/api/v1/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sections", hasSize(1)))
                .andExpect(jsonPath("$.data.sections[0].policies[*].policyId", contains((int) lastDay, (int) later)))
                .andExpect(jsonPath("$.data.sections[0].policies[0].dDay").value(0));
    }

    @Test
    void 대상별_정책은_대상을_말하는_정책과_신청할_수_있는_정책을_앞에_준다() throws Exception {
        long housing = policy("행복주택", null, "HOUSING");
        long scholarship = policy("지역 장학금", null, "SCHOLARSHIP_EDU");
        long closed = policy("대학생 여름 장학금", today.minusDays(3).atTime(18, 0), "SCHOLARSHIP_EDU");
        long open = policy("대학생 전세 지원", null, "HOUSING");
        policy("대학생 건강검진", null, "HEALTH");

        mockMvc.perform(get("/api/v1/segments/UNIVERSITY_STUDENT/policies").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].policyId", contains((int) open, (int) closed, (int) scholarship)))
                .andExpect(jsonPath("$.meta.totalElements").value(4));
        mockMvc.perform(get("/api/v1/segments/UNIVERSITY_STUDENT/policies").param("size", "3").param("page", "1"))
                .andExpect(jsonPath("$.data[*].policyId", contains((int) housing)));
    }

    @Test
    void 전체_정책은_로그인하면_내_판정을_함께_준다() throws Exception {
        long policyId = policy("청년 월세", null);
        match(policyId, "NOT_ELIGIBLE", 1);

        mockMvc.perform(get("/api/v1/policies").with(member(MEMBER)))
                .andExpect(jsonPath("$.data[0].status").value("NOT_ELIGIBLE"))
                .andExpect(jsonPath("$.data[0].statusLabel").value("대상 아님"))
                .andExpect(jsonPath("$.data[0].primaryReason").value("나이 조건 미충족"));
        mockMvc.perform(get("/api/v1/policies").with(member(MEMBER + 1)))
                .andExpect(jsonPath("$.data[0].status").doesNotExist());
        mockMvc.perform(get("/api/v1/policies"))
                .andExpect(jsonPath("$.data[0].status").doesNotExist());
    }

    @Test
    void 맞춤_혜택은_규칙으로_맞춰_본_대상_아님_정책을_맨_뒤에_준다() throws Exception {
        for (int i = 0; i < 20; i++) {
            match(policy("맞는 정책 " + i, null), "LIKELY", 1);
        }
        long excluded = policy("안 맞는 정책", null);
        match(excluded, "NOT_ELIGIBLE", 1);
        match(policy("지역만 다른 정책", null), "NOT_ELIGIBLE", null);
        match(policy("규칙 없는 정책", null), "NOT_JUDGED", null);

        mockMvc.perform(get("/api/v1/me/benefits").param("size", "50").with(member(MEMBER)))
                .andExpect(jsonPath("$.data", hasSize(21)))
                .andExpect(jsonPath("$.data[20].policyId").value(excluded))
                .andExpect(jsonPath("$.data[20].status").value("NOT_ELIGIBLE"))
                .andExpect(jsonPath("$.data[20].primaryReason").value("나이 조건 미충족"))
                .andExpect(jsonPath("$.meta.totalElements").value(21));
        // 쪽이 나뉘어도 빠지거나 겹치지 않는다
        mockMvc.perform(get("/api/v1/me/benefits").param("size", "20").param("page", "1").with(member(MEMBER)))
                .andExpect(jsonPath("$.data[*].policyId", contains((int) excluded)))
                .andExpect(jsonPath("$.meta.totalPages").value(2));
        // 추천 자리(404 화면)와 홈의 맞춤 혜택 수에는 넣지 않는다
        mockMvc.perform(get("/api/v1/me/benefits").param("size", "2").param("page", "10").with(member(MEMBER)))
                .andExpect(jsonPath("$.data", hasSize(0)))
                .andExpect(jsonPath("$.meta.totalElements").value(20));
        mockMvc.perform(get("/api/v1/me/dashboard").with(member(MEMBER)))
                .andExpect(jsonPath("$.data.matchedBenefitCount").value(20));
    }

    @Test
    void 내_정보와_대시보드는_입력한_상황으로_분류한_이름을_준다() throws Exception {
        when(memberProfileReader.read(MEMBER)).thenReturn(Optional.of(new MemberProfile(null,
                Map.of("enrollmentStatus", "ENROLLED", "schoolType", "UNIVERSITY", "employmentStatus", "SEEKING"))));

        for (String path : new String[] {"/api/v1/me/profile", "/api/v1/me/dashboard"}) {
            mockMvc.perform(get(path).with(member(MEMBER)))
                    .andExpect(jsonPath("$.data.segment").value("UNIVERSITY_STUDENT"))
                    .andExpect(jsonPath("$.data.segmentLabel").value("대학생"));
            mockMvc.perform(get(path).with(member(MEMBER + 1)))
                    .andExpect(jsonPath("$.data.segment").value("DEFAULT"));
        }
    }

    @Test
    void 없는_정책으로는_신청_기록을_남기지_못한다() throws Exception {
        long policyId = policy("청년 월세", null);

        mockMvc.perform(post("/api/v1/me/applications").with(member(MEMBER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"policyId\": 99999999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"));
        mockMvc.perform(post("/api/v1/me/applications").with(member(MEMBER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"policyId\": " + policyId + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.policyName").value("청년 월세"));
        mockMvc.perform(get("/api/v1/me/applications").with(member(MEMBER)))
                .andExpect(jsonPath("$.data[0].policyName").value("청년 월세"));
    }

    @Test
    void 신청_이력의_정책_이름은_상태를_바꿔도_나오고_정책이_없어지면_비운다() throws Exception {
        long policyId = policy("청년 월세", null);
        mockMvc.perform(post("/api/v1/me/applications").with(member(MEMBER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"policyId\": " + policyId + "}"));
        long applicationId = jdbcClient.sql("SELECT id FROM applications WHERE member_id = ?").params(MEMBER)
                .query(Long.class).single();

        mockMvc.perform(patch("/api/v1/me/applications/{id}", applicationId).with(member(MEMBER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"APPLIED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyName").value("청년 월세"));

        jdbcClient.sql("UPDATE applications SET policy_id = 99999999 WHERE id = ?").params(applicationId).update();
        mockMvc.perform(get("/api/v1/me/applications").with(member(MEMBER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].policyId").value(99999999))
                .andExpect(jsonPath("$.data[0].policyName").doesNotExist());
    }

    @Test
    void 대시보드는_관심_정책과_아직_준비하지_않은_서류를_센다() throws Exception {
        long first = policy("청년 월세", null);
        long second = policy("청년 수당", null);
        for (long policyId : new long[] {first, second}) {
            mockMvc.perform(put("/api/v1/me/favorites/{id}", policyId).with(member(MEMBER))).andExpect(status().is2xxSuccessful());
        }
        when(memberPolicyListReader.favoritePolicyIds(MEMBER)).thenReturn(List.of(first, second));
        long shared = document(first, "시험 서류 1", null, false);
        document(second, "시험 서류 1", shared, false);
        long single = document(first, "시험 서류 2", null, false);
        document(first, "시험 서류 3", null, true);

        dashboardCounts(2, 2);
        check(first, single);
        dashboardCounts(2, 1);
        // 두 정책에 필요한 서류는 두 곳 모두 준비해야 빠진다
        check(first, shared);
        dashboardCounts(2, 1);
        check(second, shared);
        dashboardCounts(2, 0);
    }

    private void dashboardCounts(int favorites, int documents) throws Exception {
        mockMvc.perform(get("/api/v1/me/dashboard").with(member(MEMBER)))
                .andExpect(jsonPath("$.data.favoriteCount").value(favorites))
                .andExpect(jsonPath("$.data.documentTodoCount").value(documents));
    }

    /** @param documentId 이미 넣은 서류를 다른 정책에도 쓸 때. 새 서류면 null */
    private long document(long policyId, String name, Long documentId, boolean govCheck) {
        if (documentId == null) {
            jdbcClient.sql("INSERT INTO document_masters (id, name, health_related) SELECT COALESCE(MAX(id), 0) + 1, ?, FALSE FROM document_masters")
                    .params(name).update();
            documentId = jdbcClient.sql("SELECT id FROM document_masters WHERE name = ?").params(name).query(Long.class).single();
        }
        jdbcClient.sql("""
                        INSERT INTO policy_documents (policy_id, document_id, requirement, gov_check, source_text, sort_order)
                        VALUES (:policy, :document, 'REQUIRED', :govCheck, '제출 서류', 1)
                        """)
                .param("policy", policyId).param("document", documentId).param("govCheck", govCheck).update();
        return documentId;
    }

    private void check(long policyId, long documentId) throws Exception {
        mockMvc.perform(put("/api/v1/me/policies/{p}/documents/{d}", policyId, documentId).with(member(MEMBER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"checked\": true}"))
                .andExpect(status().is2xxSuccessful());
    }

    private long policy(String name, LocalDateTime applyEnd) {
        return insertPolicy(name, "기관", null, applyEnd);
    }

    private long policy(String name, LocalDateTime applyEnd, String category) {
        long policyId = policy(name, applyEnd);
        jdbcClient.sql("UPDATE policies SET category = ? WHERE id = ?").params(category, policyId).update();
        return policyId;
    }

    private void match(long policyId, String status, Integer ruleVersion) {
        String reasons = "[{\"conditionName\":\"나이\",\"result\":\"FAIL\",\"sentence\":\"나이 조건 미충족\"}]";
        jdbcClient.sql("""
                        INSERT INTO user_policy_match (member_id, policy_id, status, reasons_json, rule_version, rule_recheck, judged_at)
                        VALUES (:member, :policy, :status, :reasons, :version, FALSE, CURRENT_TIMESTAMP)
                        """)
                .param("member", MEMBER).param("policy", policyId).param("status", status)
                .param("reasons", reasons)
                .param("version", ruleVersion)
                .update();
    }
}
