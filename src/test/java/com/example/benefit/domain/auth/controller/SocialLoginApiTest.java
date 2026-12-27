package com.example.benefit.domain.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.social.SocialUserInfo;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.support.ApiTestSupport;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 카카오로 로그인(API-005)하고 다시 본인 확인(API-009)을 한다. 카카오가 주는 답은 테스트가 정한다. */
class SocialLoginApiTest extends ApiTestSupport {

    @Autowired
    MemberRepository memberRepository;

    @Test
    void 가입한_계정이면_로그인하고_처음_온_계정이면_가입_토큰을_준다() throws Exception {
        join("joined");
        kakaoSays("joined");
        login().andExpect(status().isOk())
                .andExpect(jsonPath("$.data.signupRequired").value(false))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")));

        kakaoSays("first-visit");
        login().andExpect(status().isOk())
                .andExpect(jsonPath("$.data.signupRequired").value(true))
                .andExpect(jsonPath("$.data.signupToken").isNotEmpty())
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void 소셜_서버가_답하지_않으면_로그인도_본인_확인도_503이다() throws Exception {
        long memberId = join("joined");
        given(socialClients.fetchUser(eq(SocialProvider.KAKAO), any(), any(), any()))
                .willThrow(new ApiException(ErrorCode.EXTERNAL_API_FAILED));

        login().andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("EXTERNAL_API_FAILED"));
        reauthenticate(memberId).andExpect(status().isServiceUnavailable());
    }

    /**
     * 기다리는 동안 DB 연결을 잡고 있으면, 소셜 서버가 느려졌을 때 로그인 몇 건이 연결을 다 차지해 사이트 전체가 멈춘다.
     * 테스트 트랜잭션이 있으면 늘 연결을 잡고 있으므로, 트랜잭션 없이 실제로 커밋하고 끝나면 지운다.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 소셜_서버의_답은_DB_연결을_잡지_않고_기다린다() throws Exception {
        List<Boolean> holdingConnection = new ArrayList<>();
        long memberId = join("waiting");
        try {
            given(socialClients.fetchUser(eq(SocialProvider.KAKAO), any(), any(), any())).willAnswer(call -> {
                holdingConnection.add(TransactionSynchronizationManager.isActualTransactionActive());
                return new SocialUserInfo(SocialProvider.KAKAO, "waiting", null, null);
            });

            login().andExpect(status().isOk()).andExpect(jsonPath("$.data.accessToken").isNotEmpty());
            reauthenticate(memberId).andExpect(status().isOk()).andExpect(jsonPath("$.data.reauthToken").isNotEmpty());

            assertThat(holdingConnection).containsExactly(false, false);
        } finally {
            jdbcClient.sql("DELETE FROM refresh_tokens WHERE member_id = :id").param("id", memberId).update();
            jdbcClient.sql("DELETE FROM members WHERE id = :id").param("id", memberId).update();
        }
    }

    private long join(String kakaoId) {
        return memberRepository.save(Member.socialSignup(SocialProvider.KAKAO, kakaoId, null, null,
                YearMonth.of(2000, 1), Instant.now())).getId();
    }

    private void kakaoSays(String kakaoId) {
        given(socialClients.fetchUser(eq(SocialProvider.KAKAO), any(), any(), any()))
                .willReturn(new SocialUserInfo(SocialProvider.KAKAO, kakaoId, null, null));
    }

    private ResultActions login() throws Exception {
        return send(post("/api/v1/auth/social/kakao"));
    }

    private ResultActions reauthenticate(long memberId) throws Exception {
        return send(post("/api/v1/auth/reauthenticate").with(member(memberId)));
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content("""
                {"authorizationCode": "code", "redirectUri": "https://example.com/oauth/kakao"}
                """));
    }
}
