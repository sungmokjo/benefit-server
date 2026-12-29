package com.example.benefit.domain.consent.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class ConsentApiTest extends ApiTestSupport {

    private static final String ALL_AGREED = """
            {"consents": [
              {"type": "TERMS", "version": "2026-12-01", "agreed": true},
              {"type": "PRIVACY_REQUIRED", "version": "2026-12-01", "agreed": true},
              {"type": "SENSITIVE", "version": "2026-12-01", "agreed": true},
              {"type": "DOCUMENT_UPLOAD", "version": "2026-12-01", "agreed": true}
            ]}
            """;

    @Test
    void 약관_항목은_로그인_없이_현재_버전으로_준다() throws Exception {
        mockMvc.perform(get("/api/v1/terms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(5)))
                .andExpect(jsonPath("$.data.items[0].type").value("TERMS"))
                .andExpect(jsonPath("$.data.items[0].required").value(true))
                .andExpect(jsonPath("$.data.items[0].version").value("2026-12-01"))
                .andExpect(jsonPath("$.data.items[0].items", empty()))
                .andExpect(jsonPath("$.data.items[0].detailUrl").value("/terms/TERMS/2026-12-01"))
                .andExpect(jsonPath("$.data.items[2].type").value("SENSITIVE"))
                .andExpect(jsonPath("$.data.items[2].required").value(false))
                .andExpect(jsonPath("$.data.items[2].items", hasSize(4)))
                .andExpect(jsonPath("$.data.items[2].items[0]").value("장애 여부"));
    }

    @Test
    void 동의_전에는_모두_미동의이고_민감정보_입력칸을_막는다() throws Exception {
        mockMvc.perform(get("/api/v1/me/consents").with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consents", hasSize(5)))
                .andExpect(jsonPath("$.data.consents[0].agreed").value(false))
                .andExpect(jsonPath("$.data.consents[0].agreedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.reconsentRequired").value(false))
                .andExpect(jsonPath("$.data.disabledFields",
                        contains("disability", "veteran", "multicultural", "northKoreanDefector", "pregnancyStatus")));
    }

    @Test
    void 동의하면_이력이_쌓이고_현황에_반영된다() throws Exception {
        update(1L, ALL_AGREED)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consents", hasSize(4)))
                .andExpect(jsonPath("$.data.consents[0].agreedAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.effects.purgedFields", empty()))
                .andExpect(jsonPath("$.data.effects.cancelledNotifications").value(0))
                .andExpect(jsonPath("$.data.effects.reJudgment").value(nullValue()));

        mockMvc.perform(get("/api/v1/me/consents").with(member(1L)))
                .andExpect(jsonPath("$.data.consents[2].type").value("SENSITIVE"))
                .andExpect(jsonPath("$.data.consents[2].agreed").value(true))
                .andExpect(jsonPath("$.data.consents[3].type").value("NOTIFICATION"))
                .andExpect(jsonPath("$.data.consents[3].agreed").value(false))
                // 이때의 동의 문구에는 임신·출산 항목이 없다
                .andExpect(jsonPath("$.data.disabledFields", contains("pregnancyStatus")));

        // 같은 내용을 다시 보내도 이력은 늘지 않는다
        update(1L, ALL_AGREED).andExpect(status().isOk());
        assertThat(consentRows(1L)).isEqualTo(4);
    }

    @Test
    void 필수_동의를_빼면_403이다() throws Exception {
        update(1L, ALL_AGREED);

        update(1L, """
                {"consents": [{"type": "TERMS", "version": "2026-12-01", "agreed": false}]}
                """)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CONSENT_REQUIRED"));
    }

    @Test
    void 처음부터_선택_동의만_보내면_403이다() throws Exception {
        update(2L, """
                {"consents": [{"type": "SENSITIVE", "version": "2026-12-01", "agreed": true}]}
                """)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CONSENT_REQUIRED"));
        assertThat(consentRows(2L)).isZero();
    }

    @Test
    void 현재_버전이_아니면_400_OUTDATED다() throws Exception {
        update(1L, """
                {"consents": [{"type": "TERMS", "version": "2026-01-01", "agreed": true}]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("consents[0].version"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("OUTDATED"));
    }

    @Test
    void 같은_항목이_두_번이면_400_DUPLICATE다() throws Exception {
        update(1L, """
                {"consents": [
                  {"type": "TERMS", "version": "2026-12-01", "agreed": true},
                  {"type": "TERMS", "version": "2026-12-01", "agreed": true}
                ]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("DUPLICATE"));
    }

    @Test
    void 예전_버전에_동의한_필수_항목이_있으면_재동의가_필요하다() throws Exception {
        jdbcClient.sql("""
                INSERT INTO consents (member_id, consent_type, version, agreed, created_at)
                VALUES (3, 'TERMS', DATE '2026-06-01', TRUE, TIMESTAMP '2026-06-01 09:00:00')
                """).update();

        mockMvc.perform(get("/api/v1/me/consents").with(member(3L)))
                .andExpect(jsonPath("$.data.consents[0].version").value("2026-06-01"))
                .andExpect(jsonPath("$.data.reconsentRequired").value(true));
    }

    @Test
    void 바뀐_필수_약관에_동의하기_전에도_선택_동의는_철회할_수_있다() throws Exception {
        agreedToOldTerms(5L);

        update(5L, """
                {"consents": [{"type": "SENSITIVE", "version": "2026-12-01", "agreed": false}]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consents[0].agreed").value(false));
        mockMvc.perform(get("/api/v1/me/consents").with(member(5L)))
                .andExpect(jsonPath("$.data.reconsentRequired").value(true));
    }

    @Test
    void 바뀐_필수_약관에_동의하기_전에는_선택_동의를_새로_할_수_없다() throws Exception {
        agreedToOldTerms(6L);

        update(6L, """
                {"consents": [
                  {"type": "SENSITIVE", "version": "2026-12-01", "agreed": false},
                  {"type": "NOTIFICATION", "version": "2026-12-01", "agreed": true}
                ]}
                """)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CONSENT_REQUIRED"));
        assertThat(consentRows(6L)).as("하나도 저장하지 않는다").isEqualTo(3);
    }

    @Test
    void 필수_약관에_동의한_적이_없으면_철회만_보내도_403이다() throws Exception {
        update(7L, """
                {"consents": [{"type": "SENSITIVE", "version": "2026-12-01", "agreed": false}]}
                """)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CONSENT_REQUIRED"));
        assertThat(consentRows(7L)).isZero();
    }

    @Test
    void 로그인하지_않으면_401이다() throws Exception {
        mockMvc.perform(get("/api/v1/me/consents")).andExpect(status().isUnauthorized());
    }

    @Test
    void 알림_수신_동의와_철회가_알림_설정에_반영된다() throws Exception {
        notificationSettings(4L).andExpect(jsonPath("$.data.notificationConsent").value(false));

        update(4L, """
                {"consents": [
                  {"type": "TERMS", "version": "2026-12-01", "agreed": true},
                  {"type": "PRIVACY_REQUIRED", "version": "2026-12-01", "agreed": true},
                  {"type": "NOTIFICATION", "version": "2026-12-01", "agreed": true}
                ]}
                """).andExpect(status().isOk());
        notificationSettings(4L).andExpect(jsonPath("$.data.notificationConsent").value(true));

        update(4L, """
                {"consents": [{"type": "NOTIFICATION", "version": "2026-12-01", "agreed": false}]}
                """).andExpect(status().isOk());
        notificationSettings(4L).andExpect(jsonPath("$.data.notificationConsent").value(false));
    }

    /** 이용약관은 예전 버전에, 나머지는 현재 버전에 동의한 회원. */
    private void agreedToOldTerms(long memberId) {
        jdbcClient.sql("""
                INSERT INTO consents (member_id, consent_type, version, agreed, created_at)
                VALUES (:memberId, 'TERMS', DATE '2026-06-01', TRUE, TIMESTAMP '2026-06-01 09:00:00'),
                       (:memberId, 'PRIVACY_REQUIRED', DATE '2026-12-01', TRUE, TIMESTAMP '2026-12-01 09:00:00'),
                       (:memberId, 'SENSITIVE', DATE '2026-12-01', TRUE, TIMESTAMP '2026-12-01 09:00:00')
                """).param("memberId", memberId).update();
    }

    private ResultActions update(long memberId, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/me/consents").with(member(memberId))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions notificationSettings(long memberId) throws Exception {
        return mockMvc.perform(get("/api/v1/me/notification-settings").with(member(memberId)))
                .andExpect(status().isOk());
    }

    private long consentRows(long memberId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM consents WHERE member_id = :memberId")
                .param("memberId", memberId).query(Long.class).single();
    }
}
