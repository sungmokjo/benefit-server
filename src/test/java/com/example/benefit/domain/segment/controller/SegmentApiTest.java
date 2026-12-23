package com.example.benefit.domain.segment.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SegmentApiTest extends ApiTestSupport {

    @Test
    void 재학_중인_대학생은_대학생과_청년으로_분류하고_분야_순서를_준다() throws Exception {
        profile(Map.of("birthYearMonth", "2004-03", "enrollmentStatus", "ENROLLED", "schoolType", "UNIVERSITY",
                "employmentStatus", "NOT_SEEKING", "maritalStatus", "SINGLE"));

        mockMvc.perform(get("/api/v1/me/segments").with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.segments[*].code", contains("UNIVERSITY_STUDENT", "YOUTH")))
                .andExpect(jsonPath("$.data.segments[0].label").value("대학생"))
                .andExpect(jsonPath("$.data.undetermined", empty()))
                .andExpect(jsonPath("$.data.categoryPriority",
                        contains("SCHOLARSHIP_EDU", "HOUSING", "EMPLOYMENT", "ASSET", "LIVING")))
                .andExpect(jsonPath("$.data.notice")
                        .value("분류는 혜택을 보여주는 순서를 정할 때만 써요. 실제 자격은 정책마다 따로 판정해요."));
    }

    @Test
    void 취업_상태를_모르면_취업_관련_세그먼트는_판단_불가로_빠진_필드를_준다() throws Exception {
        profile(Map.of("birthYearMonth", "1996-05", "enrollmentStatus", "GRADUATED", "employmentStatus", "UNKNOWN",
                "maritalStatus", "MARRIED", "marriageYear", 2022));

        mockMvc.perform(get("/api/v1/me/segments").with(member(1L)))
                .andExpect(jsonPath("$.data.segments[*].code", contains("NEWLYWED", "YOUTH")))
                .andExpect(jsonPath("$.data.undetermined[*].code", contains("JOB_SEEKER", "EARLY_CAREER", "WORKER")))
                .andExpect(jsonPath("$.data.undetermined[0].label").value("취업준비생"))
                .andExpect(jsonPath("$.data.undetermined[0].missingFields", contains("employmentStatus")))
                .andExpect(jsonPath("$.data.undetermined[1].missingFields",
                        contains("employmentStatus", "employmentStartYearMonth")))
                .andExpect(jsonPath("$.data.categoryPriority",
                        contains("HOUSING", "FAMILY", "EMPLOYMENT", "ASSET", "LIVING")));
    }

    @Test
    void 근속_3년_이하_재직자는_사회초년생이고_넘으면_직장인만이다() throws Exception {
        profile(Map.of("birthYearMonth", "1980-01", "enrollmentStatus", "NOT_ENROLLED", "employmentStatus", "EMPLOYED",
                "employmentStartYearMonth", "2025-03", "maritalStatus", "SINGLE"));
        mockMvc.perform(get("/api/v1/me/segments").with(member(1L)))
                .andExpect(jsonPath("$.data.segments[*].code", contains("EARLY_CAREER", "WORKER", "MIDDLE_AGED")))
                .andExpect(jsonPath("$.data.categoryPriority", contains("ASSET", "HOUSING", "EMPLOYMENT", "LIVING")));

        profile(Map.of("birthYearMonth", "1980-01", "enrollmentStatus", "NOT_ENROLLED", "employmentStatus", "EMPLOYED",
                "employmentStartYearMonth", "2020-01", "maritalStatus", "MARRIED", "marriageYear", 2010));
        mockMvc.perform(get("/api/v1/me/segments").with(member(1L)))
                .andExpect(jsonPath("$.data.segments[*].code", contains("WORKER", "MIDDLE_AGED")));
    }

    @Test
    void 정보가_없으면_기본_세그먼트와_기본_분야_순서를_준다() throws Exception {
        mockMvc.perform(get("/api/v1/me/segments").with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.segments[*].code", contains("DEFAULT")))
                .andExpect(jsonPath("$.data.segments[0].label").value("기본"))
                .andExpect(jsonPath("$.data.undetermined", hasSize(7)))
                .andExpect(jsonPath("$.data.undetermined[0].missingFields", contains("enrollmentStatus", "schoolType")))
                .andExpect(jsonPath("$.data.undetermined[6].missingFields", contains("birthYearMonth")))
                .andExpect(jsonPath("$.data.categoryPriority",
                        contains("SCHOLARSHIP_EDU", "HOUSING", "EMPLOYMENT", "ASSET", "LIVING", "FAMILY", "HEALTH")));
    }

    @Test
    void 로그인하지_않으면_401이다() throws Exception {
        mockMvc.perform(get("/api/v1/me/segments")).andExpect(status().isUnauthorized());
    }

    @Test
    void 분류_결과_화면_태그는_세그먼트_이름_가구원_수_주거_형태_순이다() throws Exception {
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440",
                Map.of("birthYearMonth", "2004-03", "enrollmentStatus", "ENROLLED", "schoolType", "UNIVERSITY",
                        "housingType", "MONTHLY_RENT"),
                4, null)));

        mockMvc.perform(get("/api/v1/me/segments").with(member(1L)))
                .andExpect(jsonPath("$.data.tags", contains("대학생", "청년", "4인 가구", "월세 거주")));
    }

    @Test
    void 정보가_없으면_태그도_없다() throws Exception {
        mockMvc.perform(get("/api/v1/me/segments").with(member(1L)))
                .andExpect(jsonPath("$.data.segments[*].code", contains("DEFAULT")))
                .andExpect(jsonPath("$.data.tags", empty()));
    }

    private void profile(Map<String, Object> attributes) {
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile("11440", attributes)));
    }
}
