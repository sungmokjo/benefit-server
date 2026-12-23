package com.example.benefit.domain.aiexplanation.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AiExampleCachePurgerTest extends ApiTestSupport {

    @Autowired
    AiExampleCachePurger purger;

    @Test
    void 유효_기간이_지난_예시만_지운다() {
        long expired = insertPolicy("지난 예시");
        long valid = insertPolicy("남은 예시");
        insertCache(expired, NOW);
        insertCache(valid, NOW.plusMinutes(1));

        purger.purgeExpired();

        assertThat(jdbcClient.sql("SELECT policy_id FROM ai_example_cache").query(Long.class).list()).containsExactly(valid);
    }

    private void insertCache(long policyId, LocalDateTime cachedUntil) {
        jdbcClient.sql("""
                        INSERT INTO ai_example_cache (member_id, policy_id, input_hash, content_json, cached_until)
                        VALUES (1, :policyId, :hash, '{}', :until)
                        """)
                .param("policyId", policyId)
                .param("hash", "0".repeat(64))
                .param("until", cachedUntil)
                .update();
    }
}
