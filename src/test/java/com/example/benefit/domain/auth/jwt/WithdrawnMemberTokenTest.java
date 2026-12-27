package com.example.benefit.domain.auth.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.MemberRole;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.service.WithdrawalService;
import com.example.benefit.domain.member.service.WithdrawnMemberSweeper;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.support.ApiTestSupport;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.ResultActions;

/** 탈퇴하기 전에 받은 토큰은 유효 시간이 남아 있어도 탈퇴한 뒤에는 통하지 않는다. */
class WithdrawnMemberTokenTest extends ApiTestSupport {

    @Autowired
    MemberRepository memberRepository;

    @Autowired
    WithdrawalService withdrawalService;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    WithdrawnMemberSweeper sweeper;

    @Autowired
    OnboardingStore onboardingStore;

    private long memberId;

    @BeforeEach
    void signUp() {
        memberId = memberRepository.save(Member.socialSignup(SocialProvider.KAKAO, "leaving", null, null,
                YearMonth.of(2000, 1), Instant.now())).getId();
    }

    @Test
    void 탈퇴한_회원의_토큰으로는_저장하지_못하고_공개_화면만_볼_수_있다() throws Exception {
        String token = bearer(MemberRole.USER);
        saveSituation(token).andExpect(status().isOk());

        withdraw();

        saveSituation(token).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        assertThat(savedAnswers()).isZero();
        mockMvc.perform(get("/api/v1/terms").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());
    }

    @Test
    void 탈퇴한_운영자의_토큰으로는_운영_API도_부르지_못한다() throws Exception {
        String token = bearer(MemberRole.ADMIN);
        mockMvc.perform(get("/api/v1/admin/notices").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());

        withdraw();

        mockMvc.perform(get("/api/v1/admin/notices").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
    }

    /** 토큰을 확인한 뒤 저장하기 전에 다른 요청이 탈퇴를 끝낸 상황이다. */
    @Test
    void 저장하는_사이에_탈퇴하면_저장한_것도_지운다() throws Exception {
        during(() -> {
            withdraw();
            onboardingStore.saveStep(memberId, OnboardingStep.BASIC, Map.of("gender", "FEMALE"));
            jdbcClient.sql("INSERT INTO favorites (member_id, policy_id, policy_name, saved_at) VALUES (:id, :policy, '청년 월세 지원', :now)")
                    .param("id", memberId).param("policy", insertPolicy("청년 월세 지원")).param("now", NOW).update();
            flushAndClear();
            assertThat(savedAnswers()).isEqualTo(1);
        });
        flushAndClear();

        assertThat(savedAnswers()).isZero();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM favorites WHERE member_id = :id")
                .param("id", memberId).query(Long.class).single()).isZero();
    }

    @Test
    void 탈퇴하지_않은_회원이_저장한_것은_그대로_둔다() throws Exception {
        during(() -> onboardingStore.saveStep(memberId, OnboardingStep.BASIC, Map.of("gender", "FEMALE")));
        flushAndClear();

        assertThat(savedAnswers()).isEqualTo(1);
    }

    /** 토큰을 확인하고 요청을 처리하는 동안 work를 한다. */
    private void during(Runnable work) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, bearer(MemberRole.USER));
        try {
            new JwtAuthenticationFilter(jwtProvider, memberRepository, sweeper)
                    .doFilter(request, new MockHttpServletResponse(), (req, res) -> work.run());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private long savedAnswers() {
        return jdbcClient.sql("SELECT COUNT(*) FROM member_onboarding_answers WHERE member_id = :id")
                .param("id", memberId).query(Long.class).single();
    }

    private String bearer(MemberRole role) {
        return "Bearer " + jwtProvider.createAccessToken(memberId, role);
    }

    private void withdraw() {
        withdrawalService.withdraw(memberId, jwtProvider.createReauthToken(memberId), null);
        flushAndClear();
    }

    private ResultActions saveSituation(String token) throws Exception {
        return mockMvc.perform(put("/api/v1/me/onboarding/steps/BASIC").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"answers\": {\"gender\": \"FEMALE\"}}"));
    }
}
