package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 판정 작업의 시작·합치기·다시 하기와 결과 보관. */
class EligibilityJobTest extends ApiTestSupport {

    private static final long MEMBER = 1L;

    @Autowired
    EligibilityJobService jobService;

    @Autowired
    EligibilityJobRunner jobRunner;

    @Autowired
    EligibilitySummaryService summaryService;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    OnboardingStore onboardingStore;

    @Autowired
    ApplicationEventPublisher eventPublisher;

    @Test
    void 판정한_뒤_입력이_바뀌면_다시_판정하고_그대로면_다시_하지_않는다() throws Exception {
        completeOnboarding(MEMBER);
        onboardingStore.saveStep(MEMBER, OnboardingStep.BASIC, Map.of("birthYearMonth", "2004-03"));
        summary().andExpect(jsonPath("$.data.job.status").value("QUEUED"));
        runQueued();
        summary().andExpect(jsonPath("$.data.job.status").value("DONE"))
                .andExpect(jsonPath("$.data.judgedAt").value("2026-12-17T10:00:00+09:00"));
        summary().andExpect(jsonPath("$.data.job.status").value("DONE"));
        jdbcClient.sql("UPDATE eligibility_jobs SET requested_at = :at").param("at", NOW.minusMinutes(1)).update();

        onboardingStore.saveStep(MEMBER, OnboardingStep.BASIC, Map.of("birthYearMonth", "1990-03"));

        summary().andExpect(jsonPath("$.data.job.status").value("QUEUED"));
        assertThat(queued()).singleElement().extracting(EligibilityJob::getTriggerReason).isEqualTo("PROFILE_UPDATED");
        runQueued();
        summary().andExpect(jsonPath("$.data.job.status").value("DONE"));
    }

    @Test
    void 민감정보에_다시_동의하면_그_항목까지_넣어_다시_판정한다() throws Exception {
        completeOnboarding(MEMBER);
        summary();
        runQueued();

        agree(MEMBER, "SENSITIVE");

        summary().andExpect(jsonPath("$.data.job.status").value("QUEUED"));
    }

    @Test
    void 대기_중이면_합치고_판정_중이면_하나_더_줄_세우되_동시에_돌리지_않는다() {
        completeOnboarding(MEMBER);
        String first = jobService.start(MEMBER, "FIRST").getJobId();
        assertThat(jobService.start(MEMBER, "SECOND").getJobId()).isEqualTo(first);
        assertThat(queued()).singleElement().extracting(EligibilityJob::getTriggerReason).isEqualTo("SECOND");

        assertThat(jobService.claim(MEMBER)).get().extracting(EligibilityJob::getJobId).isEqualTo(first);
        String next = jobService.start(MEMBER, "WHILE_RUNNING").getJobId();
        assertThat(next).isNotEqualTo(first);
        assertThat(jobService.claim(MEMBER)).as("다른 판정이 도는 동안에는 시작하지 않는다").isEmpty();
        assertThat(jobService.claim(2L)).isEmpty();

        jdbcClient.sql("UPDATE eligibility_jobs SET status = 'DONE' WHERE job_id = :id").param("id", first).update();
        assertThat(jobService.claim(MEMBER)).get().extracting(EligibilityJob::getJobId).isEqualTo(next);
    }

    @Test
    void 한꺼번에_줄_선_작업이_여럿이면_최근_것_하나로_합친다() {
        completeOnboarding(MEMBER);
        insertJob("jdg_old", "QUEUED", NOW.minusMinutes(2), null);
        insertJob("jdg_new", "QUEUED", NOW.minusMinutes(1), null);

        jobRunner.run("jdg_old");

        assertThat(jdbcClient.sql("SELECT job_id, status FROM eligibility_jobs").query().listOfRows())
                .singleElement().satisfies(row -> assertThat(row.values()).containsExactly("jdg_new", "DONE"));
    }

    /** 요청 시각은 초 단위라 순서를 알 수 없을 때가 있다. 옛 작업을 최근으로 보면 볼 때마다 다시 판정하게 된다. */
    @ParameterizedTest
    @CsvSource({"jdg_a, jdg_b", "jdg_b, jdg_a"})
    void 같은_초에_요청된_작업이_둘이면_더_새로운_입력으로_판정한_것이_최근이다(String older, String newer) throws Exception {
        completeOnboarding(MEMBER);
        agree(MEMBER, "SENSITIVE");
        insertJob(older, "DONE", NOW, NOW);
        insertJob(newer, "DONE", NOW, NOW);
        jdbcClient.sql("UPDATE eligibility_jobs SET input_changed_at = CASE WHEN job_id = :newer THEN :now ELSE :before END")
                .param("newer", newer).param("now", NOW).param("before", NOW.minusSeconds(1)).update();

        summary().andExpect(jsonPath("$.data.job.jobId").value(newer))
                .andExpect(jsonPath("$.data.job.status").value("DONE"));
        assertThat(queued()).as("입력이 그대로면 다시 판정하지 않는다").isEmpty();
    }

    /**
     * 보완 질문 여러 개에 이어서 '모름'으로 답하면 바뀐 입력 없이 같은 초에 작업이 둘 생긴다. 앞의 것을 최근으로 보면 맞춤 혜택 화면이
     * 마지막 답의 판정을 60초 동안 기다리다 옛 목록을 그대로 둔다.
     */
    @ParameterizedTest
    @CsvSource({"jdg_a, jdg_b", "jdg_b, jdg_a"})
    void 같은_초에_요청되고_입력도_그대로면_나중에_끝난_작업이_최근이다(String first, String last) throws Exception {
        completeOnboarding(MEMBER);
        insertJob(first, "DONE", NOW, NOW.plusSeconds(2));
        insertJob(last, "DONE", NOW, NOW.plusSeconds(5));

        summary().andExpect(jsonPath("$.data.job.jobId").value(last));
    }

    /** 두 조회가 다른 연결에서 겹쳐야 해서, 테스트 트랜잭션 없이 실제로 커밋한다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 조회가_겹쳐도_판정_작업은_하나만_만든다() throws Exception {
        long overlapping = 9_002L;
        agree(overlapping, "PRIVACY_REQUIRED");
        completeOnboarding(overlapping);
        try {
            CompletableFuture<String> second = new CompletableFuture<>();
            String first = transactionTemplate.execute(status -> {
                String jobId = jobIdOf(overlapping);
                second.completeAsync(() -> jobIdOf(overlapping));
                assertThatThrownBy(() -> second.get(300, TimeUnit.MILLISECONDS))
                        .as("먼저 온 조회가 끝날 때까지 기다린다").isInstanceOf(TimeoutException.class);
                return jobId;
            });

            assertThat(second.get(5, TimeUnit.SECONDS)).isEqualTo(first);
            await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> assertThat(jdbcClient
                    .sql("SELECT job_id, status FROM eligibility_jobs WHERE member_id = :id").param("id", overlapping).query().listOfRows())
                    .singleElement().satisfies(row -> assertThat(row.values()).containsExactly(first, "DONE")));
        } finally {
            for (String table : List.of("user_policy_match", "eligibility_jobs", "consents", "member_onboardings")) {
                jdbcClient.sql("DELETE FROM " + table + " WHERE member_id = :id").param("id", overlapping).update();
            }
        }
    }

    @Test
    void 상황_입력을_마치지_않았거나_탈퇴한_회원은_판정하지_않고_작업을_버린다() {
        insertPolicy("청년 월세 지원");

        jobRunner.run(insertJob("jdg_left", "QUEUED", NOW, null));

        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM eligibility_jobs").query(Long.class).single()).isZero();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM user_policy_match").query(Long.class).single()).isZero();
    }

    @Test
    void 실패한_작업은_잠시_보여준_뒤_다시_조회하면_새로_시작한다() throws Exception {
        completeOnboarding(MEMBER);
        insertJob("jdg_failed", "FAILED", NOW.minusMinutes(1), NOW.minusSeconds(5));
        summary().andExpect(jsonPath("$.data.job.jobId").value("jdg_failed"))
                .andExpect(jsonPath("$.data.job.status").value("FAILED"))
                .andExpect(jsonPath("$.data.judgedAt").doesNotExist());

        jdbcClient.sql("UPDATE eligibility_jobs SET finished_at = :at").param("at", NOW.minusSeconds(11)).update();
        summary().andExpect(jsonPath("$.data.job.status").value("QUEUED"));
    }

    @Test
    void 대기한_지_오래됐는데_시작하지_않았으면_다시_요청한다() throws Exception {
        completeOnboarding(MEMBER);
        insertJob("jdg_lost", "QUEUED", NOW.minusSeconds(61), null);

        summary().andExpect(jsonPath("$.data.job.jobId").value("jdg_lost"))
                .andExpect(jsonPath("$.data.job.status").value("QUEUED"));

        assertThat(queued()).singleElement().satisfies(job -> {
            assertThat(job.getRequestedAt()).as("다시 요청한 시각").isEqualTo(NOW);
            assertThat(job.getTriggerReason()).isEqualTo("TEST");
        });
    }

    @Test
    void 판정하다_오류가_나면_실패로_남기고_다음_요청에서_다시_판정한다() throws Exception {
        completeOnboarding(MEMBER);
        insertPolicy("청년 월세 지원");
        given(memberProfileReader.read(MEMBER)).willThrow(new IllegalStateException("읽기 실패"));
        summary();
        runQueued();
        summary().andExpect(jsonPath("$.data.job.status").value("FAILED"));

        willReturn(Optional.empty()).given(memberProfileReader).read(MEMBER);
        jdbcClient.sql("UPDATE eligibility_jobs SET requested_at = :at, finished_at = :at").param("at", NOW.minusMinutes(1)).update();
        summary().andExpect(jsonPath("$.data.job.status").value("QUEUED"));
        runQueued();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM user_policy_match WHERE member_id = 1").query(Long.class).single()).isOne();
    }

    @Test
    void 서버가_꺼져_끊긴_작업은_대기로_되돌려_다시_돌린다() {
        insertJob("jdg_interrupted", "RUNNING", NOW.minusMinutes(3), null);

        jobService.resumeInterrupted();

        assertThat(queued()).extracting(EligibilityJob::getJobId).containsExactly("jdg_interrupted");
    }

    @Test
    void 여러_묶음으로_나눠도_모든_정책을_판정하고_진행률을_남긴다() throws Exception {
        completeOnboarding(MEMBER);
        for (int i = 0; i < EligibilityJobRunner.CHUNK_SIZE + 5; i++) {
            insertPolicy("정책 " + i);
        }
        summary();
        runQueued();

        assertThat(jdbcClient.sql("SELECT total_count, processed_count FROM eligibility_jobs").query().singleRow().values())
                .containsExactly(EligibilityJobRunner.CHUNK_SIZE + 5, EligibilityJobRunner.CHUNK_SIZE + 5);
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM user_policy_match").query(Long.class).single())
                .isEqualTo(EligibilityJobRunner.CHUNK_SIZE + 5);
    }

    @Test
    void 근거와_변경_이유는_암호화해_저장하고_읽을_때만_푼다() throws Exception {
        long policyId = agePolicy("만 25세 이하 지원", "25");
        born("2004-03");
        judge();
        born("1990-03");
        judge();

        assertThat(column("SELECT reasons_json FROM user_policy_match")).startsWith("enc:").doesNotContain("세");
        assertThat(column("SELECT reason_sentence FROM eligibility_changes")).startsWith("enc:").doesNotContain("세");
        mockMvc.perform(get("/api/v1/me/eligibility/policies").with(member(MEMBER)))
                .andExpect(jsonPath("$.data.items[0].policyId").value(policyId))
                .andExpect(jsonPath("$.data.items[0].reason").value("만 25세 이하 (입력: 만 36세)"));
        mockMvc.perform(get("/api/v1/me/eligibility/changes").with(member(MEMBER)))
                .andExpect(jsonPath("$.data.items[0].reason").value("[미충족] 나이: 만 36세 — 기준 '만 25세 이하'"));
    }

    @Test
    void 민감정보_동의를_철회하면_변경_이력에서_이유_문장만_바로_지운다() throws Exception {
        agree(MEMBER, "TERMS", "PRIVACY_REQUIRED", "SENSITIVE");
        agePolicy("만 25세 이하 지원", "25");
        born("2004-03");
        judge();
        born("1990-03");
        judge();

        mockMvc.perform(put("/api/v1/me/consents").with(member(MEMBER)).contentType(MediaType.APPLICATION_JSON).content("""
                {"consents": [{"type": "SENSITIVE", "version": "2026-12-01", "agreed": false}]}
                """)).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/me/eligibility/changes").with(member(MEMBER)))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].toStatus").value("NOT_ELIGIBLE"))
                .andExpect(jsonPath("$.data.items[0].reason").doesNotExist());
    }

    @Test
    void 탈퇴하면_변경_이력을_지우고_다른_회원_것은_둔다() {
        agePolicy("만 25세 이하 지원", "25");
        for (long memberId : List.of(MEMBER, 2L)) {
            completeOnboarding(memberId);
            given(memberProfileReader.read(memberId)).willReturn(Optional.of(new MemberProfile(null, Map.of("birthYearMonth", "2004-03"))));
            jobRunner.run(jobService.start(memberId, "TEST").getJobId());
            given(memberProfileReader.read(memberId)).willReturn(Optional.of(new MemberProfile(null, Map.of("birthYearMonth", "1990-03"))));
            jobRunner.run(jobService.start(memberId, "TEST").getJobId());
        }

        eventPublisher.publishEvent(new MemberWithdrawnEvent(MEMBER));

        assertThat(jdbcClient.sql("SELECT member_id FROM eligibility_changes").query(Long.class).list()).containsExactly(2L);
    }

    /** 판정이 다른 스레드에서 도는 동안 탈퇴한 상황이라, 테스트 트랜잭션 없이 실제로 커밋·롤백한다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 판정하는_동안_탈퇴하면_결과를_다시_남기지_않는다() {
        long leaving = 9_001L;
        long policyId = insertPolicy("탈퇴 확인용 정책");
        completeOnboarding(leaving);
        try {
            given(memberProfileReader.read(leaving)).willAnswer(call -> {
                eventPublisher.publishEvent(new MemberWithdrawnEvent(leaving));
                return Optional.empty();
            });

            jobRunner.run(insertJob("jdg_leaving", leaving, "QUEUED", NOW, null));

            assertThat(jdbcClient.sql("SELECT COUNT(*) FROM user_policy_match WHERE member_id = :id").param("id", leaving)
                    .query(Long.class).single()).isZero();
            assertThat(jdbcClient.sql("SELECT COUNT(*) FROM eligibility_jobs WHERE member_id = :id").param("id", leaving)
                    .query(Long.class).single()).isZero();
        } finally {
            jdbcClient.sql("DELETE FROM user_policy_match WHERE member_id = :id").param("id", leaving).update();
            jdbcClient.sql("DELETE FROM eligibility_jobs WHERE member_id = :id").param("id", leaving).update();
            jdbcClient.sql("DELETE FROM member_onboardings WHERE member_id = :id").param("id", leaving).update();
            jdbcClient.sql("DELETE FROM policies WHERE id = :id").param("id", policyId).update();
        }
    }

    /** 지우기 전의 답으로 돌던 판정이 뒤늦게 이유 문장을 남기면 지울 기회가 없다. 다른 스레드에서 도는 상황이라 실제로 커밋한다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 판정하는_동안_답을_지우면_지운_답으로_만든_이유를_남기지_않는다() {
        long memberId = 9_003L;
        long policyId = agePolicy("만 25세 이하 지원", "25");
        completeOnboarding(memberId);
        Optional<MemberProfile> young = Optional.of(new MemberProfile(null, Map.of("birthYearMonth", "2004-03")));
        Optional<MemberProfile> old = Optional.of(new MemberProfile(null, Map.of("birthYearMonth", "1990-03")));
        try {
            given(memberProfileReader.read(memberId)).willReturn(young);
            jobRunner.run(insertJob("jdg_before", memberId, "QUEUED", NOW.minusMinutes(1), null));
            given(memberProfileReader.read(memberId)).willAnswer(call -> {
                jobService.request(memberId, "SENSITIVE_CONSENT_WITHDRAWN");
                return old;
            }).willReturn(Optional.empty());

            jobRunner.run(insertJob("jdg_running", memberId, "QUEUED", NOW, null));

            await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> assertThat(jdbcClient
                    .sql("SELECT COUNT(*) FROM eligibility_jobs WHERE member_id = :id AND status IN ('QUEUED', 'RUNNING')")
                    .param("id", memberId).query(Long.class).single()).isZero());
            assertThat(jdbcClient.sql("SELECT to_status FROM eligibility_changes WHERE member_id = :id").param("id", memberId)
                    .query(String.class).list()).as("지운 답으로 '대상 아님'이 됐다는 이력").doesNotContain("NOT_ELIGIBLE");
            assertThat(jdbcClient.sql("SELECT status FROM user_policy_match WHERE member_id = :id AND policy_id = :policy")
                    .param("id", memberId).param("policy", policyId).query(String.class).single())
                    .as("지운 뒤의 답으로 다시 판정한 결과").isNotIn("LIKELY", "NOT_ELIGIBLE");
        } finally {
            for (String table : List.of("eligibility_changes", "user_policy_match", "eligibility_jobs", "member_onboardings")) {
                jdbcClient.sql("DELETE FROM " + table + " WHERE member_id = :id").param("id", memberId).update();
            }
            jdbcClient.sql("DELETE FROM eligibility_rules WHERE policy_id = :id").param("id", policyId).update();
            jdbcClient.sql("DELETE FROM policies WHERE id = :id").param("id", policyId).update();
        }
    }

    /** 서버에서는 회원 정보를 트랜잭션 밖에서 모은다. 테스트 트랜잭션 안에서는 DB 연결이 열려 있어 문제가 드러나지 않는다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 받고_있거나_신청한_정책이_있어도_끝까지_판정한다() {
        long memberId = 9_004L;
        long policyId = agePolicy("희망장학금", "34");
        long receiving = insertPolicy("푸른장학금");
        jdbcClient.sql("UPDATE policies SET target_text = '타 장학금 중복수혜 불가' WHERE id = :id").param("id", policyId).update();
        jdbcClient.sql("""
                        INSERT INTO policy_relations (policy_a_id, policy_b_id, relation_type, relation_status, message)
                        VALUES (:a, :b, 'ALLOWED', 'ACTIVE', '함께 받을 수 있음')
                        """).param("a", policyId).param("b", receiving).update();
        completeOnboarding(memberId);
        given(memberProfileReader.read(memberId))
                .willReturn(Optional.of(new MemberProfile(null, Map.of("birthYearMonth", "2004-03"))));
        given(memberPolicyListReader.trackedPolicies(memberId))
                .willReturn(List.of(new TrackedPolicy(receiving, PolicyOrigin.RECEIVING)));
        try {
            jobRunner.run(insertJob("jdg_tracked", memberId, "QUEUED", NOW, null));

            assertThat(jdbcClient.sql("SELECT status FROM eligibility_jobs WHERE member_id = :id").param("id", memberId)
                    .query(String.class).single()).isEqualTo("DONE");
            assertThat(jdbcClient.sql("SELECT status FROM user_policy_match WHERE member_id = :id AND policy_id = :policy")
                    .param("id", memberId).param("policy", policyId).query(String.class).single()).isEqualTo("LIKELY");
        } finally {
            for (String table : List.of("eligibility_changes", "user_policy_match", "eligibility_jobs", "member_onboardings")) {
                jdbcClient.sql("DELETE FROM " + table + " WHERE member_id = :id").param("id", memberId).update();
            }
            jdbcClient.sql("DELETE FROM policy_relations WHERE policy_a_id = :id").param("id", policyId).update();
            jdbcClient.sql("DELETE FROM eligibility_rules WHERE policy_id = :id").param("id", policyId).update();
            jdbcClient.sql("DELETE FROM policies WHERE id IN (:ids)").param("ids", List.of(policyId, receiving)).update();
        }
    }

    @Test
    void 받고_있는_정책이_생겨_볼_것이_공고의_중복_수혜로_바뀐_것은_변경으로_남기지_않고_신청_가능성_높음이_바뀌면_남긴다() {
        long undecided = agePolicy("희망장학금", "34");
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, group_no, condition_name, condition_type, profile_field, rule_operator,
                            criterion_text, rule_status)
                        VALUES (:policyId, 2, '성적', 'EXTRA', 'unstructured', 'UNSTRUCTURED', '성적 우수자', 'APPROVED')
                        """).param("policyId", undecided).update();
        long likely = agePolicy("나래장학금", "34");
        jdbcClient.sql("UPDATE policies SET target_text = '타 장학금 중복수혜 불가'").update();
        long receiving = insertPolicy("푸른장학금");
        born("2004-03");
        judge();
        assertThat(statuses()).containsEntry(undecided, "NOTICE_CHECK").containsEntry(likely, "LIKELY");

        given(memberPolicyListReader.trackedPolicies(MEMBER))
                .willReturn(List.of(new TrackedPolicy(receiving, PolicyOrigin.RECEIVING)));
        judge();

        assertThat(statuses()).containsEntry(undecided, "DUPLICATE_CHECK").containsEntry(likely, "DUPLICATE_CHECK");
        assertThat(jdbcClient.sql("SELECT policy_id FROM eligibility_changes").query(Long.class).list()).containsExactly(likely);
    }

    @Test
    void 이름만_적은_받은_지원을_지우면_변경_이력에서_그_이름이_든_이유_문장도_지운다() throws Exception {
        agePolicy("희망장학금", "34");
        long rent = agePolicy("청년 월세 지원", "34");
        jdbcClient.sql("UPDATE policies SET target_text = '타 장학금 중복수혜 불가'").update();
        jdbcClient.sql("UPDATE policies SET target_text = '주거급여 수급자 제외' WHERE id = :id").param("id", rent).update();
        born("2004-03");
        judge();
        int scholarship = receive("교내 성적장학금");
        receive("주거급여");
        given(memberPolicyListReader.receivedNames(MEMBER)).willReturn(List.of("주거급여", "교내 성적장학금"));
        judge();
        assertThat(changeReasons()).hasSize(2).allMatch(Objects::nonNull);
        insertJob("jdg_running", "RUNNING", NOW, null);

        mockMvc.perform(delete("/api/v1/me/received-benefits/" + scholarship).with(member(MEMBER))).andExpect(status().isNoContent());

        assertThat(changeReasons()).containsExactlyInAnyOrder(null,
                "[확인 필요] 중복 수혜: 받고 있거나 신청한 주거급여와 함께 받지 못할 수 있어요. 이 정책 공고에서 중복 수혜 기준을 확인해 주세요.");
        // 지우기 전의 이름으로 돌고 있던 판정이 문장을 다시 남기지 않게 멈춘다
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM eligibility_jobs WHERE job_id = 'jdg_running'").query(Long.class).single()).isZero();
        assertThat(queued()).hasSize(1);
    }

    private int receive(String name) throws Exception {
        return JsonPath.read(mockMvc.perform(post("/api/v1/me/received-benefits").with(member(MEMBER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"policyName\": \"%s\"}".formatted(name)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.data.receivedId");
    }

    private List<String> changeReasons() throws Exception {
        flushAndClear();
        List<Map<String, Object>> items = JsonPath.read(mockMvc.perform(get("/api/v1/me/eligibility/changes").with(member(MEMBER)))
                .andReturn().getResponse().getContentAsString(), "$.data.items");
        return items.stream().map(item -> (String) item.get("reason")).toList();
    }

    private Map<Long, String> statuses() {
        return jdbcClient.sql("SELECT policy_id, status FROM user_policy_match WHERE member_id = :id").param("id", MEMBER)
                .query((row, index) -> Map.entry(row.getLong(1), row.getString(2))).list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private ResultActions summary() throws Exception {
        return mockMvc.perform(get("/api/v1/me/eligibility/summary").with(member(MEMBER)));
    }

    private String jobIdOf(long memberId) {
        return summaryService.summary(memberId).job().jobId();
    }

    private void judge() {
        completeOnboarding(MEMBER);
        jobRunner.run(jobService.start(MEMBER, "TEST").getJobId());
    }

    private void runQueued() {
        queued().forEach(job -> jobRunner.run(job.getJobId()));
    }

    private List<EligibilityJob> queued() {
        flushAndClear();
        return entityManager.createQuery("SELECT j FROM EligibilityJob j WHERE j.status = :status", EligibilityJob.class)
                .setParameter("status", JobStatus.QUEUED).getResultList();
    }

    private void born(String birthYearMonth) {
        given(memberProfileReader.read(MEMBER))
                .willReturn(Optional.of(new MemberProfile("11440", Map.of("birthYearMonth", birthYearMonth))));
    }

    private String column(String sql) {
        return jdbcClient.sql(sql).query(String.class).single();
    }

    private String insertJob(String jobId, String status, LocalDateTime requestedAt, LocalDateTime finishedAt) {
        return insertJob(jobId, MEMBER, status, requestedAt, finishedAt);
    }

    private String insertJob(String jobId, long memberId, String status, LocalDateTime requestedAt, LocalDateTime finishedAt) {
        jdbcClient.sql("""
                        INSERT INTO eligibility_jobs (job_id, member_id, status, trigger_reason, requested_at, finished_at)
                        VALUES (:jobId, :memberId, :status, 'TEST', :requestedAt, :finishedAt)
                        """)
                .param("jobId", jobId).param("memberId", memberId).param("status", status)
                .param("requestedAt", requestedAt).param("finishedAt", finishedAt).update();
        return jobId;
    }

    /** 상시 신청이고 나이 조건 하나(만 N세 이하)만 있는 정책. */
    private long agePolicy(String name, String maxAge) {
        long policyId = insertPolicy(name);
        jdbcClient.sql("UPDATE policies SET apply_always_open = TRUE WHERE id = :id").param("id", policyId).update();
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, condition_name, condition_type, profile_field, rule_operator,
                            rule_value, criterion_text, rule_status)
                        VALUES (:policyId, '나이', 'CORE', 'age', 'LTE', :maxAge, :criterion, 'APPROVED')
                        """)
                .param("policyId", policyId).param("maxAge", maxAge).param("criterion", "만 " + maxAge + "세 이하").update();
        return policyId;
    }
}
