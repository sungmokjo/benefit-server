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
              {"type": "AGE_14_OR_OLDER", "version": "2026-12-01", "agreed": true},
              {"type": "SENSITIVE", "version": "2026-12-01", "agreed": true},
              {"type": "DOCUMENT_UPLOAD", "version": "2026-12-01", "agreed": true}
            ]}
            """;

    @Test
    void 약관_항목은_로그인_없이_현재_버전으로_준다() throws Exception {
        mockMvc.perform(get("/api/v1/terms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(6)))
                .andExpect(jsonPath("$.data.items[0].type").value("TERMS"))
                .andExpect(jsonPath("$.data.items[0].required").value(true))
                .andExpect(jsonPath("$.data.items[0].version").value("2026-12-01"))
                .andExpect(jsonPath("$.data.items[0].versionLabel").value("1.0"))
                .andExpect(jsonPath("$.data.items[0].rows", empty()))
                .andExpect(jsonPath("$.data.items[0].detailUrl").value("/terms/TERMS/2026-12-01"))
                .andExpect(jsonPath("$.data.items[1].type").value("PRIVACY_REQUIRED"))
                .andExpect(jsonPath("$.data.items[1].title").value("개인정보 수집·이용 동의"))
                .andExpect(jsonPath("$.data.items[1].lead").value("판정에 필요한 항목만 수집해요. 주민등록번호는 받지 않아요."))
                .andExpect(jsonPath("$.data.items[1].rows", hasSize(4)))
                .andExpect(jsonPath("$.data.items[1].rows[0].items").value("이메일, 생년월"))
                .andExpect(jsonPath("$.data.items[1].rows[0].purpose").value("회원 식별, 만 나이 계산"))
                .andExpect(jsonPath("$.data.items[1].rows[0].retention").value("탈퇴 시까지"))
                .andExpect(jsonPath("$.data.items[1].rows[3].items").value("서비스 이용 기록"))
                .andExpect(jsonPath("$.data.items[1].rows[3].retention").value("3개월"))
                .andExpect(jsonPath("$.data.items[1].notice.title").value("동의를 철회할 수 있어요"))
                .andExpect(jsonPath("$.data.items[2].type").value("AGE_14_OR_OLDER"))
                .andExpect(jsonPath("$.data.items[2].title").value("만 14세 이상입니다"))
                .andExpect(jsonPath("$.data.items[2].required").value(true))
                .andExpect(jsonPath("$.data.items[3].type").value("SENSITIVE"))
                .andExpect(jsonPath("$.data.items[3].required").value(false))
                .andExpect(jsonPath("$.data.items[3].description").value("동의하지 않으면 관련 조건은 '확인 필요'로 표시돼요."))
                .andExpect(jsonPath("$.data.items[3].rows", hasSize(1)))
                .andExpect(jsonPath("$.data.items[3].rows[0].items").value("장애 여부, 국가보훈대상 여부, 다문화가족 여부"))
                .andExpect(jsonPath("$.data.items[3].rows[0].retention").value("탈퇴 또는 철회 시까지"))
                .andExpect(jsonPath("$.data.items[4].type").value("DOCUMENT_UPLOAD"))
                .andExpect(jsonPath("$.data.items[4].description").value("업로드할 때 다시 물어봐요."))
                .andExpect(jsonPath("$.data.items[4].notice").value(nullValue()))
                .andExpect(jsonPath("$.data.items[5].type").value("NOTIFICATION"));
    }

    @Test
    void 동의_전에는_모두_미동의이고_민감정보_입력칸을_막는다() throws Exception {
        mockMvc.perform(get("/api/v1/me/consents").with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consents", hasSize(6)))
                .andExpect(jsonPath("$.data.consents[0].agreed").value(false))
                .andExpect(jsonPath("$.data.consents[0].agreedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.consents[1].title").value("개인정보 수집·이용 동의"))
                .andExpect(jsonPath("$.data.consents[1].required").value(true))
                .andExpect(jsonPath("$.data.consents[1].versionLabel").value("1.0"))
                .andExpect(jsonPath("$.data.reconsentRequired").value(false))
                .andExpect(jsonPath("$.data.disabledFields",
                        contains("disability", "veteran", "multicultural", "northKoreanDefector")));
    }

    @Test
    void 동의하면_이력이_쌓이고_현황에_반영된다() throws Exception {
        update(1L, ALL_AGREED)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consents", hasSize(5)))
                .andExpect(jsonPath("$.data.consents[0].agreedAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.effects.purgedFields", empty()))
                .andExpect(jsonPath("$.data.effects.cancelledNotifications").value(0))
                .andExpect(jsonPath("$.data.effects.reJudgment").value(nullValue()));

        mockMvc.perform(get("/api/v1/me/consents").with(member(1L)))
                .andExpect(jsonPath("$.data.consents[3].type").value("SENSITIVE"))
                .andExpect(jsonPath("$.data.consents[3].agreed").value(true))
                .andExpect(jsonPath("$.data.consents[5].type").value("NOTIFICATION"))
                .andExpect(jsonPath("$.data.consents[5].agreed").value(false))
                .andExpect(jsonPath("$.data.reconsentRequired").value(false))
                .andExpect(jsonPath("$.data.disabledFields", empty()));

        // 같은 내용을 다시 보내도 이력은 늘지 않는다
        update(1L, ALL_AGREED).andExpect(status().isOk());
        assertThat(consentRows(1L)).isEqualTo(5);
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
    void 만_14세_이상_확인을_빼면_403이다() throws Exception {
        update(4L, """
                {"consents": [
                  {"type": "TERMS", "version": "2026-12-01", "agreed": true},
                  {"type": "PRIVACY_REQUIRED", "version": "2026-12-01", "agreed": true}
                ]}
                """)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CONSENT_REQUIRED"));
        assertThat(consentRows(4L)).isZero();
    }

    @Test
    void 가입_화면의_전체_동의는_6개_항목을_한_번에_저장한다() throws Exception {
        update(6L, """
                {"consents": [
                  {"type": "TERMS", "version": "2026-12-01", "agreed": true},
                  {"type": "PRIVACY_REQUIRED", "version": "2026-12-01", "agreed": true},
                  {"type": "AGE_14_OR_OLDER", "version": "2026-12-01", "agreed": true},
                  {"type": "SENSITIVE", "version": "2026-12-01", "agreed": true},
                  {"type": "DOCUMENT_UPLOAD", "version": "2026-12-01", "agreed": true},
                  {"type": "NOTIFICATION", "version": "2026-12-01", "agreed": true}
                ]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consents", hasSize(6)))
                .andExpect(jsonPath("$.data.consents[5].title").value("맞춤 정책·신청 일정 알림 수신"))
                .andExpect(jsonPath("$.data.consents[5].versionLabel").value("1.0"));
    }

    @Test
    void 이미_가입한_회원에게_새_필수_항목이_생기면_재동의가_필요하다() throws Exception {
        agree(5L, "TERMS", "PRIVACY_REQUIRED");

        mockMvc.perform(get("/api/v1/me/consents").with(member(5L)))
                .andExpect(jsonPath("$.data.consents[2].type").value("AGE_14_OR_OLDER"))
                .andExpect(jsonPath("$.data.consents[2].agreed").value(false))
                .andExpect(jsonPath("$.data.reconsentRequired").value(true));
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
                  {"type": "AGE_14_OR_OLDER", "version": "2026-12-01", "agreed": true},
                  {"type": "NOTIFICATION", "version": "2026-12-01", "agreed": true}
                ]}
                """).andExpect(status().isOk());
        notificationSettings(4L).andExpect(jsonPath("$.data.notificationConsent").value(true));

        update(4L, """
                {"consents": [{"type": "NOTIFICATION", "version": "2026-12-01", "agreed": false}]}
                """).andExpect(status().isOk());
        notificationSettings(4L).andExpect(jsonPath("$.data.notificationConsent").value(false));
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
