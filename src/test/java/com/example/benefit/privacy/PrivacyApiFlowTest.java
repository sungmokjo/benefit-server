package com.example.benefit.privacy;

import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.YearMonth;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 개인정보 열람·항목 삭제를 실제 API 흐름으로 확인한다:
 * 상황 입력(API-016)·내 정보 수정(API-019)으로 저장 → 개인정보 열람(API-022)에 저장됨 표시 → 항목 삭제(API-025).
 */
class PrivacyApiFlowTest extends ApiTestSupport {

    @Autowired MemberRepository memberRepository;

    @Test
    void items_saved_through_onboarding_and_profile_show_as_stored_and_can_be_deleted() throws Exception {
        long memberId = memberRepository.save(Member.socialSignup(SocialProvider.KAKAO, "kakao-flow", "me@example.com",
                "다원", YearMonth.of(2004, 3), Instant.now())).getId();

        mockMvc.perform(put("/api/v1/me/onboarding/steps/BASIC").with(member(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"answers": {"birthYearMonth": "2004-03", "regionCode": "11440", "gender": "FEMALE"}}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/me/onboarding/steps/ECONOMY").with(member(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"answers": {"householdMonthlyIncome": {"mode": "AMOUNT", "amount": 3000000}}}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/me/profile").with(member(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"answers": {"HOUSEHOLD": {"householdSize": 4}}}
                                """))
                .andExpect(status().isAccepted()); // 재판정 요청이 들어가므로 202

        mockMvc.perform(get("/api/v1/me/privacy").with(member(memberId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'birthYearMonth')].stored").value(contains(true)))
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'sigunguCode')].stored").value(contains(true)))
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'gender')].stored").value(contains(true)))
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'householdMonthlyIncome')].stored").value(contains(true)))
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'householdSize')].stored").value(contains(true)))
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'educationLevel')].stored").value(contains(false)))
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'email')].stored").value(contains(true)));

        mockMvc.perform(delete("/api/v1/me/profile/items/gender").with(member(memberId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deletedItem").value("gender"));
        mockMvc.perform(delete("/api/v1/me/profile/items/birthYearMonth").with(member(memberId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/me/privacy").with(member(memberId)))
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'gender')].stored").value(contains(false)))
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'householdSize')].stored").value(contains(true)));
    }
}
