package com.example.benefit.domain.inquiry.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/** 문의 상세(API-150). 목록과 답변은 inquiry.AdminInquiryController가 맡는다. 번호·주소는 모두 가상의 값이다. */
class InquiryAdminApiTest extends ApiTestSupport {

    private static final long MEMBER_ID = 4242L;

    @Test
    void 상세는_가린_본문만_주고_열람_기록을_남긴다() throws Exception {
        long inquiryId = insert("ETC", "환급 문의 hong@example.com", """
                2026-12-10에 신청했어요. 신한 110-123-456789로 입금해 주세요.
                주민번호 900101-1234567, 전화 02-123-4567입니다.""");

        String response = mockMvc.perform(get("/api/v1/admin/inquiries/{id}", inquiryId).with(editor("op_kim")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inquiryId").value(inquiryId))
                .andExpect(jsonPath("$.data.maskedTitle").value("환급 문의 [가린 정보]"))
                .andExpect(jsonPath("$.data.maskedBody").value("""
                        2026-12-10에 신청했어요. 신한 [가린 정보]로 입금해 주세요.
                        주민번호 [가린 정보], 전화 [가린 정보]입니다."""))
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-16T09:00:00+09:00"))
                .andExpect(jsonPath("$.data.dueAt").value("2026-12-18T23:59:59+09:00"))
                .andExpect(jsonPath("$.data.attachmentCount").value(0))
                .andExpect(jsonPath("$.data.answer").value(nullValue()))
                .andExpect(jsonPath("$.data.answeredAt").value(nullValue()))
                .andReturn().getResponse().getContentAsString();

        assertThat(response).doesNotContain("hong@", "110-123", "900101", "02-123", "" + MEMBER_ID, "memberId");
        assertThat(auditLogs("INQUIRY", inquiryId)).containsExactly("op_kim INQUIRY_VIEWED");
        mockMvc.perform(get("/api/v1/admin/inquiries/999999").with(editor())).andExpect(status().isNotFound());
    }

    @Test
    void 기존_운영자_API로_답변하면_상세에_답변이_보인다() throws Exception {
        long inquiryId = insert("ACCOUNT", "탈퇴하고 싶어요", "방법을 알려 주세요");

        mockMvc.perform(get("/api/v1/admin/inquiries").with(editor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].inquiryId").value(inquiryId))
                .andExpect(jsonPath("$.data[0].title").value("탈퇴하고 싶어요"));
        mockMvc.perform(put("/api/v1/admin/inquiries/{id}/answer", inquiryId).with(editor())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\": \"마이페이지에서 탈퇴할 수 있어요\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/inquiries/{id}", inquiryId).with(editor()))
                .andExpect(jsonPath("$.data.status").value("ANSWERED"))
                .andExpect(jsonPath("$.data.answer").value("마이페이지에서 탈퇴할 수 있어요"))
                .andExpect(jsonPath("$.data.answeredAt").isNotEmpty());
    }

    @ParameterizedTest
    @CsvSource({"JUDGMENT, RESULT", "BENEFIT, POLICY", "ACCOUNT, ACCOUNT", "APPLICATION, ETC", "BUG, ETC", "ETC, ETC"})
    void 문의_분류를_운영자_화면의_유형으로_바꿔_준다(String category, String type) throws Exception {
        mockMvc.perform(get("/api/v1/admin/inquiries/{id}", insert(category, "제목", "본문")).with(editor()))
                .andExpect(jsonPath("$.data.type").value(type));
    }

    @Test
    void 편집자만_볼_수_있다() throws Exception {
        long inquiryId = insert("ETC", "제목", "본문");

        mockMvc.perform(get("/api/v1/admin/inquiries/{id}", inquiryId).with(manager("op_boss"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/inquiries/{id}", inquiryId).with(member(MEMBER_ID))).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/inquiries/{id}", inquiryId)).andExpect(status().isUnauthorized());
        assertThat(auditLogs("INQUIRY", inquiryId)).isEmpty();
    }

    /** 2026-12-16(수) 9시에 접수한 문의 */
    private long insert(String category, String title, String content) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO inquiries (member_id, category, title, content, status, created_at, updated_at)
                        VALUES (:memberId, :category, :title, :content, 'RECEIVED', :createdAt, :createdAt)
                        """)
                .param("memberId", MEMBER_ID).param("category", category).param("title", title).param("content", content)
                .param("createdAt", OffsetDateTime.parse("2026-12-16T09:00:00+09:00"))
                .update(keyHolder, "id");
        long inquiryId = keyHolder.getKey().longValue();
        // 시각은 앱과 같은 방식(JPA)으로 다시 넣는다. SQL로 직접 넣으면 MySQL에서 9시간 어긋난다
        entityManager.createQuery("UPDATE InquiryEntity i SET i.createdAt = :createdAt WHERE i.id = :id")
                .setParameter("createdAt", OffsetDateTime.parse("2026-12-16T09:00:00+09:00"))
                .setParameter("id", inquiryId)
                .executeUpdate();
        return inquiryId;
    }
}
