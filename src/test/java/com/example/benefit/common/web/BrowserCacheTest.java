package com.example.benefit.common.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 어떤 응답을 브라우저가 잠깐 기억해도 되는지(Cache-Control). */
class BrowserCacheTest extends ApiTestSupport {

    @BeforeEach
    void setUp() {
        jdbcClient.sql("""
                INSERT INTO policies (id, name, apply_always_open, amount_exact, created_at, updated_at)
                VALUES (1, '청년 월세 지원', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """).update();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/home", "/api/v1/codes/regions", "/api/v1/codes/policy-filters"})
    void same_answer_for_everyone_is_remembered_for_five_minutes(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, private"));
        mockMvc.perform(get(path).with(member(1L))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, private"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/notices", "/api/v1/faqs", "/api/v1/legal-documents/TERMS"})
    void what_operators_edit_is_remembered_for_one_minute(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, private"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/policies", "/api/v1/policies/1", "/api/v1/segments/YOUTH/policies"})
    void policies_are_remembered_only_without_login(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, private"))
                // 로그인한 뒤에는 로그인 전에 받은 응답을 쓰지 않는다
                .andExpect(header().stringValues("Vary", org.hamcrest.Matchers.hasItem("Authorization")));
        // 관심 표시와 판정이 들어 있어 기억하면 방금 바꾼 것이 안 보인다
        mockMvc.perform(get(path).with(member(1L))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    @Test
    void errors_and_member_apis_are_never_remembered() throws Exception {
        mockMvc.perform(get("/api/v1/policies/999")).andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mockMvc.perform(get("/api/v1/me/favorites").with(member(1L)))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }
}
