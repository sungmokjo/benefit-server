package com.example.benefit.onboarding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.repository.ConsentRepository;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 민감정보 약관은 동의를 철회하면 즉시 파기한다고 안내한다. 상황 입력에 저장한 답이 그렇게 지워지는지 확인한다. */
class SensitiveAnswerWithdrawalTest extends ApiTestSupport {

    private static final long MEMBER = 1L;
    private static final Map<String, Object> ANSWERS = Map.of("disability", "true", "multicultural", "DECLINED");
    /** ANSWERS에서 민감정보를 지우고 남은 것 */
    private static final Map<String, Object> PURGED = Map.of("multicultural", "DECLINED");

    @Autowired
    OnboardingStore onboardingStore;

    @Autowired
    SensitiveAnswerWithdrawalHandler withdrawalHandler;

    @Autowired
    ConsentRepository consentRepository;

    @Autowired
    ConsentService consentService;

    @Autowired
    MemberRepository memberRepository;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Test
    void 동의를_철회하면_민감_항목의_답만_지우고_무엇을_지웠는지_알려_준다() throws Exception {
        agree(MEMBER, "TERMS", "PRIVACY_REQUIRED", "SENSITIVE");
        mockMvc.perform(put("/api/v1/me/onboarding/steps/OTHER").with(member(MEMBER))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"answers": {"maritalStatus": "SINGLE", "disability": "true", "veteran": "false",
                                             "multicultural": "DECLINED"}}
                                """))
                .andExpect(status().isOk());

        changeConsent(false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.effects.purgedFields", containsInAnyOrder("disability", "veteran")));

        Map<String, Object> kept = Map.of("maritalStatus", "SINGLE", "multicultural", "DECLINED");
        assertThat(onboardingStore.allAnswers(MEMBER)).isEqualTo(Map.of(OnboardingStep.OTHER, kept));
        changeConsent(true).andExpect(status().isOk());
        assertThat(onboardingStore.allAnswers(MEMBER)).as("다시 동의해도 돌아오지 않는다")
                .isEqualTo(Map.of(OnboardingStep.OTHER, kept));
    }

    /** 보완 질문은 답한 항목을 30일 동안 다시 묻지 않는다. 답을 지웠는데 묻지도 않으면 판정이 계속 '확인 필요'로 남는다. */
    @Test
    void 다시_동의하면_지운_항목을_보완_질문에서_바로_묻는다() throws Exception {
        agree(MEMBER, "TERMS", "PRIVACY_REQUIRED", "SENSITIVE");
        jdbcClient.sql("""
                        INSERT INTO user_policy_match (member_id, policy_id, status, missing_fields, reasons_json, rule_recheck, judged_at)
                        VALUES (:member, :policy, 'NEEDS_INFO', 'disability,multicultural', '[]', FALSE, :now)
                        """)
                .param("member", MEMBER).param("policy", insertPolicy("장애인 활동 지원")).param("now", NOW).update();
        answerFollowUp("disability", "true");
        answerFollowUp("multicultural", "DECLINED");

        changeConsent(false);
        changeConsent(true);

        mockMvc.perform(get("/api/v1/me/follow-up-questions").with(member(MEMBER)))
                .andExpect(jsonPath("$.data.questions[*].questionId", contains("flup_disability")));
    }

    @Test
    void 철회하고도_남아_있던_답은_서버가_켜질_때_지우고_동의_중인_답은_둔다() {
        long withdrawn = 1L;
        long agreed = 2L;
        long neverAsked = 3L;
        long agreedAgain = 4L;
        for (long memberId : List.of(withdrawn, agreed, neverAsked, agreedAgain)) {
            onboardingStore.saveStep(memberId, OnboardingStep.OTHER, ANSWERS);
        }
        consentHistory(withdrawn, true, false);
        consentHistory(agreed, true);
        consentHistory(agreedAgain, true, false, true);

        startUp();

        assertThat(sensitiveStepOf(withdrawn)).isEqualTo(PURGED);
        for (long memberId : List.of(agreed, neverAsked, agreedAgain)) {
            assertThat(sensitiveStepOf(memberId)).as("회원 " + memberId).isEqualTo(ANSWERS);
        }
    }

    /** 회원마다 따로 커밋하는지 보려고 테스트 트랜잭션 없이 돌리고, 끝나면 지운다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 읽지_못하는_답이_있는_회원이_있어도_나머지_회원의_답은_지운다() {
        long unreadable = 9_101L;
        long withdrawn = 9_102L;
        try {
            for (long memberId : List.of(unreadable, withdrawn)) {
                onboardingStore.saveStep(memberId, OnboardingStep.OTHER, ANSWERS);
                consentHistory(memberId, true, false);
            }
            jdbcClient.sql("UPDATE member_onboarding_answers SET answers_enc = 'broken' WHERE member_id = :id")
                    .param("id", unreadable).update();

            startUp();

            assertThat(sensitiveStepOf(withdrawn)).isEqualTo(PURGED);
        } finally {
            for (String table : List.of("member_onboarding_answers", "member_onboardings", "consents")) {
                jdbcClient.sql("DELETE FROM " + table + " WHERE member_id IN (:ids)")
                        .param("ids", List.of(unreadable, withdrawn)).update();
            }
        }
    }

    private void startUp() {
        new WithdrawnSensitiveAnswerPurge(consentRepository, consentService, memberRepository, withdrawalHandler,
                transactionTemplate).onStartup();
    }

    private Map<String, Object> sensitiveStepOf(long memberId) {
        return onboardingStore.allAnswers(memberId).get(OnboardingStep.OTHER);
    }

    private void consentHistory(long memberId, boolean... agreed) {
        for (boolean each : agreed) {
            consentRepository.append(memberId, ConsentType.SENSITIVE, LocalDate.of(2026, 12, 1), each, NOW);
        }
    }

    private ResultActions changeConsent(boolean agreed) throws Exception {
        return mockMvc.perform(put("/api/v1/me/consents").with(member(MEMBER)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"consents\": [{\"type\": \"SENSITIVE\", \"version\": \"2026-12-01\", \"agreed\": " + agreed + "}]}"));
    }

    private void answerFollowUp(String field, String value) throws Exception {
        mockMvc.perform(post("/api/v1/me/follow-up-questions/flup_" + field + "/answers").with(member(MEMBER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\": \"" + value + "\"}"))
                .andExpect(status().isAccepted());
    }
}
