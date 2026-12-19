package com.example.benefit.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import com.example.benefit.global.ai.StructuredAiClient;
import com.example.benefit.global.time.KoreanTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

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

    @Autowired
    protected JdbcClient jdbcClient;

    @MockitoBean
    protected MemberProfileReader memberProfileReader;

    /** 관심 정책·신청 이력(기본: 빈 목록). */
    @MockitoBean
    protected MemberPolicyListReader memberPolicyListReader;

    /** 실제 Claude API는 부르지 않는다(기본: available()=false). */
    @MockitoBean
    protected StructuredAiClient aiClient;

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

    private static RequestPostProcessor operator(String operatorId, String role) {
        return authentication(new UsernamePasswordAuthenticationToken(operatorId, null,
                List.of(new SimpleGrantedAuthority(role))));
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

    @TestConfiguration
    static class FixedClockConfig {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW.atZone(KoreanTime.ZONE).toInstant(), KoreanTime.ZONE);
        }
    }
}
