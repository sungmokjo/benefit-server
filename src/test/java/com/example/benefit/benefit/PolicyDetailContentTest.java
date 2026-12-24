package com.example.benefit.benefit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.common.time.KstTime;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** 정책 상세(API-035)가 수집해 둔 원문·출처와 회원의 판정·관심 여부를 주는지 본다. */
class PolicyDetailContentTest extends ApiTestSupport {

    private static final long MEMBER = 7L;

    @Test
    void 원문의_대상과_기준과_내용을_설명으로_주고_출처와_분야를_준다() throws Exception {
        long policyId = collected("만성질환자\n", "중위소득 50% 이하", "본인부담금 차액 지원");

        mockMvc.perform(get("/api/v1/policies/{policyId}", policyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.description")
                        .value("[지원 대상]\n만성질환자\n\n[선정 기준]\n중위소득 50% 이하\n\n[지원 내용]\n본인부담금 차액 지원"))
                .andExpect(jsonPath("$.data.card.category").value("HEALTH"))
                .andExpect(jsonPath("$.data.card.source.sourceName").value("정부24 공공서비스(혜택) 정보"))
                .andExpect(jsonPath("$.data.card.source.sourceModifiedAt").value("2026-08-11"))
                .andExpect(jsonPath("$.data.card.isFavorite").value(false))
                .andExpect(jsonPath("$.data.card.status").doesNotExist());
    }

    @Test
    void 없는_원문은_제목도_빼고_모두_없으면_설명을_뺀다() throws Exception {
        mockMvc.perform(get("/api/v1/policies/{policyId}", collected(null, " ", "월 20만원")))
                .andExpect(jsonPath("$.data.description").value("[지원 내용]\n월 20만원"));
        mockMvc.perform(get("/api/v1/policies/{policyId}", collected(null, null, null)))
                .andExpect(jsonPath("$.data.description").doesNotExist());
    }

    @Test
    void 로그인하면_내_판정과_관심_여부를_주고_남의_것은_주지_않는다() throws Exception {
        long policyId = collected("만성질환자", null, null);
        jdbcClient.sql("INSERT INTO favorites (member_id, policy_id, policy_name, saved_at) VALUES (?, ?, '정책', CURRENT_TIMESTAMP)")
                .params(MEMBER, policyId).update();
        jdbcClient.sql("INSERT INTO user_policy_match (member_id, policy_id, status, reasons_json, rule_recheck, judged_at) VALUES (?, ?, 'NEEDS_INFO', '', FALSE, CURRENT_TIMESTAMP)")
                .params(MEMBER, policyId).update();

        mockMvc.perform(get("/api/v1/policies/{policyId}", policyId).with(member(MEMBER)))
                .andExpect(jsonPath("$.data.card.isFavorite").value(true))
                .andExpect(jsonPath("$.data.card.status").value("NEEDS_INFO"))
                .andExpect(jsonPath("$.data.card.statusLabel").isNotEmpty());
        mockMvc.perform(get("/api/v1/policies/{policyId}", policyId).with(member(MEMBER + 1)))
                .andExpect(jsonPath("$.data.card.isFavorite").value(false))
                .andExpect(jsonPath("$.data.card.status").doesNotExist());
    }

    /** 저장한 판정은 하루에 한 번 새로 고친다. 그사이 신청이 시작됐는데 '모집 예정'을 주면 화면이 신청 버튼을 막는다. */
    @Test
    void 신청_기간과_맞지_않는_예전_판정은_주지_않는다() throws Exception {
        LocalDateTime now = KstTime.now().toLocalDateTime();

        expectStatus(judged("UPCOMING", now.minusMinutes(30), now.plusDays(10))).doesNotExist();
        expectStatus(judged("CLOSED", now.minusDays(10), now.plusDays(10))).doesNotExist();
        // 날짜만 있는 마감(자정)은 그날 끝까지다
        expectStatus(judged("CLOSED", now.minusDays(10), now.toLocalDate().atStartOfDay())).doesNotExist();

        expectStatus(judged("UPCOMING", now.plusDays(1), now.plusDays(10))).value("UPCOMING");
        expectStatus(judged("CLOSED", now.minusDays(10), now.minusDays(1))).value("CLOSED");
        expectStatus(judged("LIKELY", now.minusDays(10), now.plusDays(10))).value("LIKELY");

        // 마감일이 없어도 원문이 '마감'이라고 한 정책은 끝난 것이다
        long closedWithoutDate = judged("CLOSED", null, null);
        expectStatus(closedWithoutDate).doesNotExist();
        jdbcClient.sql("UPDATE policies SET apply_period_text = '마감' WHERE id = ?").param(closedWithoutDate).update();
        expectStatus(closedWithoutDate).value("CLOSED");
    }

    /** 화면이 '||'로 나눠 한 줄씩 보여준다(정책 상세의 contactLines). 다른 글자로 바꾸면 한 줄로 붙는다. */
    @Test
    void 여러_문의처는_원문의_구분자_그대로_준다() throws Exception {
        long policyId = collected(null, null, null);
        jdbcClient.sql("UPDATE policies SET contact_text = '복지상담센터/129||건강보험공단/1577-1000' WHERE id = ?")
                .param(policyId).update();

        mockMvc.perform(get("/api/v1/policies/{policyId}/application-guide", policyId))
                .andExpect(jsonPath("$.data.agency.contact").value("복지상담센터/129||건강보험공단/1577-1000"));
    }

    private long judged(String status, LocalDateTime start, LocalDateTime end) {
        long policyId = collected(null, null, null);
        jdbcClient.sql("UPDATE policies SET apply_start_at = ?, apply_end_at = ?, apply_always_open = FALSE WHERE id = ?")
                .params(start, end, policyId).update();
        jdbcClient.sql("INSERT INTO user_policy_match (member_id, policy_id, status, reasons_json, rule_recheck, judged_at) VALUES (?, ?, ?, '', FALSE, CURRENT_TIMESTAMP)")
                .params(MEMBER, policyId, status).update();
        return policyId;
    }

    private StatusCheck expectStatus(long policyId) throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/policies/{policyId}", policyId).with(member(MEMBER)));
        return new StatusCheck(result);
    }

    private record StatusCheck(ResultActions result) {
        void doesNotExist() throws Exception {
            result.andExpect(status().isOk()).andExpect(jsonPath("$.data.card.status").doesNotExist());
        }

        void value(String status) throws Exception {
            result.andExpect(status().isOk()).andExpect(jsonPath("$.data.card.status").value(status));
        }
    }

    private long collected(String target, String criteria, String support) {
        long policyId = insertPolicyWithTexts("차상위 본인부담 경감대상자 지원", target, support, null);
        jdbcClient.sql("""
                        UPDATE policies SET selection_criteria = :criteria, source = 'GOV24', category = 'HEALTH',
                               source_policy_id = :sourcePolicyId, source_modified_at = '2026-08-11 09:07:47' WHERE id = :id
                        """)
                .param("criteria", criteria).param("sourcePolicyId", "S" + policyId).param("id", policyId)
                .update();
        return policyId;
    }
}
