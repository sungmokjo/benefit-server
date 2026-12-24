package com.example.benefit.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.common.ai.AiPrompt;
import com.example.benefit.common.ai.StructuredAiClient;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.aiexplanation.dto.ExampleContent;
import com.example.benefit.domain.aiexplanation.service.AiExampleService;
import com.example.benefit.domain.eligibility.service.EligibilityJobService;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import com.example.benefit.notification.NewMatchAlertDispatcher;
import com.example.benefit.notification.NewMatchReader;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 처리 정지 요청을 '완료'로 처리하면 저장한 상황 정보를 정말 쓰지 않는지 처음부터 끝까지 확인한다.
 * 판정은 커밋된 뒤 다른 스레드에서 돌아, 테스트 트랜잭션 없이 실제로 저장하고 끝나면 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
class PrivacySuspensionFlowTest {

    private static final String REQUESTS = "/api/v1/me/privacy/suspension-requests";
    private static final String ADMIN_REQUESTS = "/api/v1/admin/privacy/suspension-requests";
    private static final String OPERATOR = "operator-suspension";

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    MemberRepository memberRepository;

    @Autowired
    MemberProfileReader memberProfileReader;

    @Autowired
    EligibilityJobService jobService;

    @Autowired
    NewMatchAlertDispatcher alertDispatcher;

    @Autowired
    AiExampleService exampleService;

    @MockitoBean
    StructuredAiClient aiClient;

    @MockitoSpyBean
    NewMatchReader matchReader;

    private final List<Long> policyIds = new ArrayList<>();
    private MockMvc mockMvc;
    private long memberId;
    private long policyId;

    @BeforeEach
    void judgedMember() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        memberId = memberRepository.save(Member.socialSignup(SocialProvider.KAKAO, "suspend-" + System.nanoTime(),
                "me@example.com", "김정지", YearMonth.of(2003, 5), Instant.now())).getId();
        for (String type : List.of("TERMS", "PRIVACY_REQUIRED", "NOTIFICATION")) {
            jdbcClient.sql("""
                            INSERT INTO consents (member_id, consent_type, version, agreed, created_at)
                            VALUES (?, ?, DATE '2026-12-01', TRUE, CURRENT_TIMESTAMP)
                            """)
                    .params(memberId, type).update();
        }
        policyId = insertPolicyForLowIncome("먼저 있던 정책");
        answer("BASIC", "{\"birthYearMonth\": \"2003-05\", \"regionCode\": \"11440\", \"gender\": \"FEMALE\"}");
        answer("HOUSEHOLD", "{\"householdSize\": 1}");
        answer("ECONOMY", "{\"householdMonthlyIncome\": {\"mode\": \"AMOUNT\", \"amount\": 1000000}}");
        asMember(post("/api/v1/me/onboarding/complete")).andExpect(status().isAccepted());
        asMember(get("/api/v1/me/eligibility/summary")).andExpect(status().isOk());
        awaitJudged(policyId);
        // 첫 판정 결과는 알리지 않고 '본 것'으로만 남는다
        assertThat(alertDispatcher.dispatch(OffsetDateTime.now())).isZero();
    }

    @AfterEach
    void cleanUp() {
        awaitNoJob();
        jdbcClient.sql("DELETE FROM audit_logs WHERE actor = ?").param(OPERATOR).update();
        for (String table : List.of("member_onboarding_answers", "member_onboardings", "consents", "eligibility_changes",
                "user_policy_match", "eligibility_jobs", "ai_example_cache", "notifications", "notification_dispatches",
                "privacy_suspension_requests")) {
            jdbcClient.sql("DELETE FROM " + table + " WHERE member_id = ?").param(memberId).update();
        }
        jdbcClient.sql("DELETE FROM members WHERE id = ?").param(memberId).update();
        for (Long id : policyIds) {
            jdbcClient.sql("DELETE FROM user_policy_match WHERE policy_id = ?").param(id).update();
            jdbcClient.sql("DELETE FROM eligibility_rules WHERE policy_id = ?").param(id).update();
            jdbcClient.sql("DELETE FROM policies WHERE id = ?").param(id).update();
        }
    }

    @Test
    void 완료하면_만들어_둔_판정_결과와_AI_예시를_지운다() throws Exception {
        jdbcClient.sql("""
                        INSERT INTO eligibility_changes (member_id, policy_id, from_status, to_status, reason_sentence,
                            trigger_reason, changed_at)
                        VALUES (?, ?, 'NEEDS_INFO', 'NOT_ELIGIBLE', '소득 기준중위소득 약 39%', 'DAILY_REFRESH', CURRENT_TIMESTAMP)
                        """)
                .params(memberId, policyId).update();
        jdbcClient.sql("""
                        INSERT INTO ai_example_cache (member_id, policy_id, input_hash, content_json, cached_until)
                        VALUES (?, ?, 'hash', 'null', TIMESTAMP '2099-01-01 00:00:00')
                        """)
                .params(memberId, policyId).update();

        process(request(), "COMPLETED");

        assertThat(List.of(count("user_policy_match"), count("eligibility_jobs"), count("eligibility_changes"),
                count("ai_example_cache"))).containsOnly(0L);
    }

    @Test
    void 완료하면_저장한_상황_정보로_더는_판정하지_않는다() throws Exception {
        process(request(), "COMPLETED");

        asMember(get("/api/v1/me/eligibility/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.processingSuspended").value(true))
                .andExpect(jsonPath("$.data.job").value(nullValue()))
                .andExpect(jsonPath("$.data.judgedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.counts.LIKELY").value(0));
        asMember(get("/api/v1/me/policies/{id}/eligibility", policyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NOT_JUDGED"))
                .andExpect(jsonPath("$.data.reasons").value(empty()))
                .andExpect(jsonPath("$.data.missingFields").value(empty()));

        // 다른 기능이 판정을 요청해도 결과가 생기지 않는다
        jobService.start(memberId, "DAILY_REFRESH");
        awaitNoJob();
        assertThat(count("user_policy_match")).isZero();
    }

    @Test
    void 완료하면_상황_정보를_쓰는_다른_기능도_없는_정보로_본다() throws Exception {
        asMember(get("/api/v1/me/income/ratio")).andExpect(status().isOk());

        process(request(), "COMPLETED");

        assertThat(memberProfileReader.read(memberId)).isEmpty();
        asMember(get("/api/v1/me/income/ratio")).andExpect(status().isUnprocessableContent());
        // 내 정보를 보고 고치거나 지우는 일은 그대로 된다
        asMember(get("/api/v1/me/privacy"))
                .andExpect(jsonPath("$.data.items[?(@.itemKey == 'householdMonthlyIncome')].stored").value(everyItem(is(true))));
    }

    @Test
    void 완료하면_새_맞춤_정책_알림이_가지_않는다() throws Exception {
        process(request(), "COMPLETED");

        insertPolicyForLowIncome("정지 뒤에 나온 정책");
        jobService.start(memberId, "DAILY_REFRESH");
        awaitNoJob();

        alertDispatcher.dispatch(OffsetDateTime.now());
        assertThat(notificationTypes()).doesNotContain("NEW_MATCH");
    }

    @Test
    void AI_예시를_만드는_동안_완료되면_예시를_저장하지_않는다() throws Exception {
        jdbcClient.sql("UPDATE policies SET target_text = :text, support_content = :text WHERE id = :id")
                .param("text", "만 19~34세 무주택 청년에게 월세를 매달 지원합니다. 신청은 복지로 누리집에서 합니다.")
                .param("id", policyId).update();
        long requestId = request();
        given(aiClient.available()).willReturn(true);
        given(aiClient.generate(any(AiPrompt.class), eq(ExampleContent.class))).willAnswer(call -> {
            process(requestId, "COMPLETED");
            return new ExampleContent(List.of("월세 부담을 덜 수 있어요.", "매달 월세를 도와줘요."), List.of());
        });

        exampleService.examples(memberId, policyId);

        verify(aiClient).generate(any(AiPrompt.class), eq(ExampleContent.class));
        assertThat(count("ai_example_cache")).isZero();
    }

    @Test
    void 알림을_보내는_동안_완료돼도_다시_켰을_때_한꺼번에_알리지_않는다() throws Exception {
        long requestId = request();
        // 알림 작업이 보낼 회원 목록을 읽은 직후에 정지된다
        doAnswer(call -> {
            process(requestId, "COMPLETED");
            return List.of(memberId);
        }).doReturn(List.of(memberId)).when(matchReader).findJudgedMemberIds();
        alertDispatcher.dispatch(OffsetDateTime.now());

        long newPolicyId = insertPolicyForLowIncome("정지 중에 나온 정책");
        asMember(post(REQUESTS + "/resume")).andExpect(status().isOk());
        awaitJudged(newPolicyId);
        alertDispatcher.dispatch(OffsetDateTime.now());

        assertThat(notificationTypes()).doesNotContain("NEW_MATCH");
    }

    @Test
    void 거절하면_판정과_알림이_그대로다() throws Exception {
        process(request(), "REJECTED");

        asMember(get("/api/v1/me/eligibility/summary"))
                .andExpect(jsonPath("$.data.processingSuspended").value(false))
                .andExpect(jsonPath("$.data.counts.LIKELY").value(not(0)));
        assertThat(memberProfileReader.read(memberId)).isPresent();
    }

    @Test
    void 회원이_해제하면_다시_판정하고_그동안_나온_정책은_한꺼번에_알리지_않는다() throws Exception {
        long requestId = request();
        process(requestId, "COMPLETED");
        long newPolicyId = insertPolicyForLowIncome("정지 중에 나온 정책");

        asMember(post(REQUESTS + "/resume"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].requestId").value(requestId))
                .andExpect(jsonPath("$.data[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.data[0].resumedAt").isNotEmpty());

        awaitJudged(newPolicyId);
        asMember(get("/api/v1/me/eligibility/summary"))
                .andExpect(jsonPath("$.data.processingSuspended").value(false))
                .andExpect(jsonPath("$.data.job.status").value("DONE"));
        assertThat(alertDispatcher.dispatch(OffsetDateTime.now())).isZero();
        assertThat(notificationTypes()).doesNotContain("NEW_MATCH");
    }

    @Test
    void 정지하지_않은_회원이_해제해도_아무_일도_없다() throws Exception {
        long requestId = request();

        asMember(post(REQUESTS + "/resume"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].requestId").value(requestId))
                .andExpect(jsonPath("$.data[0].status").value("RECEIVED"))
                .andExpect(jsonPath("$.data[0].resumedAt").value(nullValue()));

        assertThat(count("eligibility_jobs")).isOne();
    }

    @Test
    void 운영자_목록에는_요청한_회원이_보이고_회원_목록에는_없다() throws Exception {
        long requestId = request();

        asOperator(get(ADMIN_REQUESTS).param("status", "RECEIVED").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.requestId == %d)].memberId".formatted(requestId)).value(is(List.of((int) memberId))))
                .andExpect(jsonPath("$.data[?(@.requestId == %d)].memberName".formatted(requestId)).value(is(List.of("김정지"))));
        asMember(get(REQUESTS)).andExpect(jsonPath("$.data[0].memberId").doesNotExist());
    }

    @Test
    void 처리하면_회원_알림함과_감사_기록에_남는다() throws Exception {
        long requestId = request();

        process(requestId, "COMPLETED");

        assertThat(notificationTypes()).containsExactly("PRIVACY_REQUEST_PROCESSED");
        assertThat(jdbcClient.sql("""
                        SELECT CONCAT(actor, ' ', action, ' ', detail) FROM audit_logs
                        WHERE target_type = 'PRIVACY_SUSPENSION_REQUEST' AND target_id = ?
                        """)
                .param(String.valueOf(requestId)).query(String.class).list())
                .containsExactly(OPERATOR + " PRIVACY_SUSPENSION_PROCESSED COMPLETED");
    }

    private void answer(String step, String answers) throws Exception {
        asMember(put("/api/v1/me/onboarding/steps/{step}", step).content("{\"answers\": " + answers + "}"))
                .andExpect(status().isOk());
    }

    private long request() throws Exception {
        String body = asMember(post(REQUESTS).content("{\"content\": \"판정에 소득 정보를 쓰지 말아 주세요\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.requestId")).longValue();
    }

    private void process(long requestId, String result) throws Exception {
        asOperator(put(ADMIN_REQUESTS + "/{id}/process", requestId)
                .content("{\"status\": \"" + result + "\", \"resultMessage\": \"확인했어요\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(result));
    }

    private ResultActions asMember(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(login(String.valueOf(memberId), "ROLE_MEMBER")).contentType(MediaType.APPLICATION_JSON));
    }

    private ResultActions asOperator(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(login(OPERATOR, "ROLE_ADMIN_EDITOR")).contentType(MediaType.APPLICATION_JSON));
    }

    private static RequestPostProcessor login(String name, String role) {
        return authentication(new UsernamePasswordAuthenticationToken(name, null, List.of(new SimpleGrantedAuthority(role))));
    }

    /** 가구 월소득이 기준중위소득 100% 이하면 신청 가능성이 높은 정책. */
    private long insertPolicyForLowIncome(String name) {
        LocalDate today = LocalDate.now(KoreanTime.ZONE);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO policies (name, organization, apply_start_at, apply_end_at, source_url)
                        VALUES (:name, '시험 기관', :start, :end, 'https://www.gov.kr/x')
                        """)
                .param("name", name)
                .param("start", today.minusDays(10).atStartOfDay())
                .param("end", today.plusDays(60).atStartOfDay())
                .update(key, "id");
        long id = key.getKey().longValue();
        policyIds.add(id);
        jdbcClient.sql("""
                        INSERT INTO eligibility_rules (policy_id, group_no, group_logic, condition_name, condition_type,
                            profile_field, rule_operator, rule_value, unit, criterion_text, source_excerpt, source_url,
                            rule_status, rule_version, recheck_required)
                        VALUES (?, 1, 'AND', '소득', 'CORE', 'householdMonthlyIncome', 'LTE', '100', 'MEDIAN_PERCENT',
                            '기준중위소득 100% 이하', '기준중위소득 100% 이하', 'https://www.gov.kr/x', 'APPROVED', 1, FALSE)
                        """)
                .param(id).update();
        return id;
    }

    private void awaitJudged(long policy) {
        await().atMost(10, TimeUnit.SECONDS).until(() -> jdbcClient.sql(
                        "SELECT COUNT(*) FROM user_policy_match WHERE member_id = ? AND policy_id = ? AND status = 'LIKELY'")
                .params(memberId, policy).query(Long.class).single() == 1);
        awaitNoJob();
    }

    private void awaitNoJob() {
        await().atMost(10, TimeUnit.SECONDS).until(() -> jdbcClient.sql(
                        "SELECT COUNT(*) FROM eligibility_jobs WHERE member_id = ? AND status IN ('QUEUED', 'RUNNING')")
                .param(memberId).query(Long.class).single() == 0);
    }

    private long count(String table) {
        return jdbcClient.sql("SELECT COUNT(*) FROM " + table + " WHERE member_id = ?").param(memberId).query(Long.class).single();
    }

    private List<String> notificationTypes() {
        return jdbcClient.sql("SELECT type FROM notifications WHERE member_id = ? ORDER BY id").param(memberId)
                .query(String.class).list();
    }
}
