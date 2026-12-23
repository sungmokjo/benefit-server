package com.example.benefit.domain.faq.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class FaqAdminApiTest extends ApiTestSupport {

    @BeforeEach
    void 기초_데이터의_FAQ를_비운다() {
        jdbcClient.sql("DELETE FROM faqs").update();
    }

    @Test
    void 등록하면_맨_뒤에_놓이고_보이는_것만_공개_API에_나온다() throws Exception {
        long visible = created("ACCOUNT", "탈퇴는 어떻게 하나요?", true);
        String response = create(editor("op_kim"), body("PRIVACY", "숨긴 질문", false, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.category").value("PRIVACY"))
                .andExpect(jsonPath("$.data.categoryLabel").value("개인정보"))
                .andExpect(jsonPath("$.data.question").value("숨긴 질문"))
                .andExpect(jsonPath("$.data.answer").value("답변"))
                .andExpect(jsonPath("$.data.visible").value(false))
                .andExpect(jsonPath("$.data.sortOrder").value(2))
                .andExpect(jsonPath("$.data.updatedAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andReturn().getResponse().getContentAsString();
        long hidden = faqId(response);

        mockMvc.perform(get("/api/v1/admin/faqs").with(manager("op_boss")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].faqId", contains((int) visible, (int) hidden)))
                .andExpect(jsonPath("$.meta.totalElements").value(2));
        mockMvc.perform(get("/api/v1/faqs")).andExpect(jsonPath("$.data[*].faqId", contains((int) visible)));
        assertThat(auditLogs("FAQ", hidden)).containsExactly("op_kim FAQ_CHANGED");
    }

    @Test
    void 수정하고_삭제한다() throws Exception {
        long faqId = created("ETC", "질문", true);

        update(faqId, body("BENEFIT", "고친 질문", true, 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.categoryLabel").value("혜택·정책 정보"))
                .andExpect(jsonPath("$.data.question").value("고친 질문"))
                .andExpect(jsonPath("$.data.version").value(2));
        update(faqId, body("ETC", "늦은 수정", true, 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
        mockMvc.perform(get("/api/v1/faqs")).andExpect(jsonPath("$.data[0].question").value("고친 질문"));

        mockMvc.perform(delete("/api/v1/admin/faqs/{id}", faqId).with(editor())).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/faqs/{id}", faqId).with(editor())).andExpect(status().isNotFound());
        update(faqId, body("ETC", "없는 질문", true, 2)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/faqs")).andExpect(jsonPath("$.data[*].faqId", not(hasItem((int) faqId))));
    }

    @Test
    void 순서를_바꾸면_목록과_공개_API의_순서가_바뀌고_version은_그대로다() throws Exception {
        long first = created("ETC", "첫째", true);
        long second = created("ETC", "둘째", true);
        long third = created("ETC", "셋째", true);

        reorder(List.of(third, first, second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].faqId", contains((int) third, (int) first, (int) second)))
                .andExpect(jsonPath("$.data[*].sortOrder", contains(1, 2, 3)))
                .andExpect(jsonPath("$.data[*].version", contains(1, 1, 1)));

        mockMvc.perform(get("/api/v1/admin/faqs").with(editor()))
                .andExpect(jsonPath("$.data[*].faqId", contains((int) third, (int) first, (int) second)))
                .andExpect(jsonPath("$.data[*].version", contains(1, 1, 1)));
        mockMvc.perform(get("/api/v1/faqs").param("category", "ETC"))
                .andExpect(jsonPath("$.data[*].faqId", contains((int) third, (int) first, (int) second)));
        update(first, body("ETC", "첫째", true, 1)).andExpect(status().isOk());
        assertThat(auditLogs("FAQ", "ALL")).containsExactly("operator-1 FAQ_CHANGED");
    }

    @Test
    void 순서에_빠지거나_없는_FAQ가_있으면_409_겹치면_400() throws Exception {
        long first = created("ETC", "첫째", true);
        long second = created("ETC", "둘째", true);

        for (List<Long> outdated : List.of(List.of(second), List.of(second, first, 999_999L), List.of(second, 999_999L))) {
            reorder(outdated).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
        }
        reorder(List.of(second, first, second))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("faqIds[2]"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("DUPLICATE"));
        reorder(List.of()).andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/admin/faqs").with(editor()))
                .andExpect(jsonPath("$.data[*].faqId", contains((int) first, (int) second)));
    }

    @Test
    void 필수값이_없거나_길면_400() throws Exception {
        invalid("{\"question\": \"q\", \"answer\": \"a\", \"visible\": true}", "category", "REQUIRED");
        invalid("{\"category\": \"ETC\", \"question\": \" \", \"answer\": \"a\", \"visible\": true}", "question", "REQUIRED");
        invalid("{\"category\": \"ETC\", \"question\": \"q\", \"answer\": \"a\"}", "visible", "REQUIRED");
        invalid("{\"category\": \"ETC\", \"question\": \"" + "가".repeat(101) + "\", \"answer\": \"a\", \"visible\": true}",
                "question", "RANGE");
        invalid("{\"category\": \"ETC\", \"question\": \"q\", \"answer\": \"" + "가".repeat(2001) + "\", \"visible\": true}",
                "answer", "RANGE");
        create(editor(), body("ETC", "가".repeat(100), true, null)).andExpect(status().isCreated());
    }

    @Test
    void 편집자만_고칠_수_있다() throws Exception {
        long faqId = created("ETC", "질문", true);

        create(manager("op_boss"), body("ETC", "q", true, null)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/admin/faqs/{id}", faqId).with(manager("op_boss"))).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/admin/faqs/order").with(manager("op_boss"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"faqIds\": []}")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/faqs").with(member(1L))).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/faqs").param("size", "1").with(editor()))
                .andExpect(jsonPath("$.data", hasSize(1)));
    }

    private static String body(String category, String question, boolean visible, Integer version) {
        return "{\"category\": \"%s\", \"question\": \"%s\", \"answer\": \"답변\", \"visible\": %s%s}"
                .formatted(category, question, visible, version == null ? "" : ", \"version\": " + version);
    }

    private ResultActions create(RequestPostProcessor operator, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/faqs").with(operator).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long created(String category, String question, boolean visible) throws Exception {
        return faqId(create(editor(), body(category, question, visible, null)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private static long faqId(String response) {
        return ((Number) JsonPath.read(response, "$.data.faqId")).longValue();
    }

    private ResultActions update(long faqId, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/admin/faqs/{id}", faqId).with(editor())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions reorder(List<Long> faqIds) throws Exception {
        return mockMvc.perform(put("/api/v1/admin/faqs/order").with(editor())
                .contentType(MediaType.APPLICATION_JSON).content("{\"faqIds\": " + faqIds + "}"));
    }

    private void invalid(String body, String field, String reason) throws Exception {
        create(editor(), body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value(reason));
    }
}
