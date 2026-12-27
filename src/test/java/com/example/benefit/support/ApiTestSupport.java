package com.example.benefit.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

import com.example.benefit.domain.auth.social.SocialClients;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import com.example.benefit.common.ai.StructuredAiClient;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.followup.FollowUpService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(ApiTestSupport.FixedClockConfig.class)
public abstract class ApiTestSupport {

    /** 명세 예시와 같은 날(2026-12-17 한국 시간)을 오늘로 둔다. */
    public static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 10, 0);

    @Autowired
    protected MockMvc mockMvc;

    @PersistenceContext
    protected EntityManager entityManager;

    @Autowired
    private JdbcClient rawJdbcClient;

    /**
     * 테스트 데이터를 SQL로 넣고 확인한다. 실행할 때마다 JPA가 아직 DB에 쓰지 않은 변경을 먼저 반영하고(flush)
     * 영속성 컨텍스트를 비워(clear), SQL로 확인하는 값과 SQL로 바꾼 뒤 서비스가 읽는 값이 실제 DB와 같게 한다.
     */
    protected final JdbcClient jdbcClient = sql -> {
        flushAndClear();
        return rawJdbcClient.sql(sql);
    };

    @MockitoBean
    protected MemberProfileReader memberProfileReader;

    /** 관심 정책·신청 이력(기본: 빈 목록). */
    @MockitoBean
    protected MemberPolicyListReader memberPolicyListReader;

    /** 보완 질문 목록(기본: 실제 구현). */
    @MockitoSpyBean
    protected FollowUpService followUpService;

    /** 실제 Claude API는 부르지 않는다(기본: available()=false). */
    @MockitoBean
    protected StructuredAiClient aiClient;

    /** 카카오·네이버 서버는 부르지 않는다. */
    @MockitoBean
    protected SocialClients socialClients;

    /** 정책 설명은 요청한 스레드에서 만든다. 다른 스레드에서는 커밋하지 않은 테스트 데이터가 보이지 않는다. */
    @TestBean(name = "aiSummaryExecutor", methodName = "runInCallerThread")
    private TaskExecutor aiSummaryExecutor;

    static TaskExecutor runInCallerThread() {
        return new SyncTaskExecutor();
    }

    protected static RequestPostProcessor member(long memberId) {
        return authentication(new UsernamePasswordAuthenticationToken(String.valueOf(memberId), null,
                List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));
    }

    protected static RequestPostProcessor editor() {
        return editor("operator-1");
    }

    protected static RequestPostProcessor editor(String operatorId) {
        return operator(operatorId, "ROLE_ADMIN_EDITOR");
    }

    protected static RequestPostProcessor approver(String operatorId) {
        return operator(operatorId, "ROLE_ADMIN_APPROVER");
    }

    protected static RequestPostProcessor manager(String operatorId) {
        return operator(operatorId, "ROLE_ADMIN_MANAGER");
    }

    private static RequestPostProcessor operator(String operatorId, String role) {
        return authentication(new UsernamePasswordAuthenticationToken(operatorId, null,
                List.of(new SimpleGrantedAuthority(role))));
    }

    /** 그 대상에 남은 감사 로그를 "행위자 행위" 꼴로, 남은 순서대로 준다. */
    protected List<String> auditLogs(String targetType, Object targetId) {
        return jdbcClient.sql("""
                        SELECT CONCAT(actor, ' ', action) FROM audit_logs
                        WHERE target_type = :type AND target_id = :id ORDER BY id
                        """)
                .param("type", targetType)
                .param("id", targetId.toString())
                .query(String.class).list();
    }

    protected long insertPolicy(String name) {
        return insertPolicy(name, null, null, null);
    }

    protected long insertPolicy(String name, String organization, LocalDateTime applyStart, LocalDateTime applyEnd) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO policies (name, organization, apply_start_at, apply_end_at, source_url)
                        VALUES (:name, :organization, :applyStart, :applyEnd, :sourceUrl)
                        """)
                .param("name", name)
                .param("organization", organization)
                .param("applyStart", applyStart)
                .param("applyEnd", applyEnd)
                .param("sourceUrl", "https://www.gov.kr/portal/rcvfvrSvc/dtlEx/0001")
                .update(keyHolder, "id");
        return keyHolder.getKey().longValue();
    }

    /** 원문 필드가 있는 정책(비교·AI 설명용). */
    protected long insertPolicyWithTexts(String name, String target, String supportContent, String amountText) {
        long policyId = insertPolicy(name);
        jdbcClient.sql("""
                        UPDATE policies SET target_text = :target, support_content = :support, amount_text = :amount
                        WHERE id = :id
                        """)
                .param("target", target)
                .param("support", supportContent)
                .param("amount", amountText)
                .param("id", policyId)
                .update();
        return policyId;
    }

    protected long documentId(String name) {
        return jdbcClient.sql("SELECT id FROM document_masters WHERE name = :name").param("name", name).query(Long.class).single();
    }

    protected void agree(long memberId, String... consentTypes) {
        for (String type : consentTypes) {
            jdbcClient.sql("""
                            INSERT INTO consents (member_id, consent_type, version, agreed, created_at)
                            VALUES (:memberId, :type, DATE '2026-12-01', TRUE, :now)
                            """)
                    .param("memberId", memberId)
                    .param("type", type)
                    .param("now", NOW)
                    .update();
        }
    }

    /** 상황 입력을 마친 회원으로 만든다(답은 넣지 않는다). 이미 있으면 그대로 둔다. */
    protected void completeOnboarding(long memberId) {
        jdbcClient.sql("""
                        INSERT INTO member_onboardings (member_id, status, completed_at, created_at, updated_at)
                        VALUES (:memberId, 'COMPLETED', :now, :now, :now)
                        ON DUPLICATE KEY UPDATE status = 'COMPLETED'
                        """)
                .param("memberId", memberId)
                .param("now", NOW)
                .update();
    }

    /** JPA 변경을 DB에 반영하고 영속성 컨텍스트를 비운다. 테스트 트랜잭션은 끝에 롤백되므로 커밋은 하지 않는다. */
    protected void flushAndClear() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            entityManager.flush();
            entityManager.clear();
        }
    }

    @TestConfiguration
    static class FixedClockConfig {

        /**
         * 테스트는 요청들이 한 트랜잭션(한 영속성 컨텍스트)을 같이 쓴다. 운영처럼 요청마다 새로 읽도록
         * 요청이 끝날 때마다 변경을 반영하고 영속성 컨텍스트를 비운다.
         */
        @Bean
        MockMvcBuilderCustomizer clearPersistenceContextAfterEachRequest(EntityManager entityManager) {
            return builder -> builder.alwaysDo(result -> {
                if (TransactionSynchronizationManager.isActualTransactionActive()) {
                    entityManager.flush();
                    entityManager.clear();
                }
            });
        }

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW.atZone(KoreanTime.ZONE).toInstant(), KoreanTime.ZONE);
        }
    }
}
