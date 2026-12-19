package com.example.benefit.domain.aiexplanation.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AiExampleCacheRepository {

    private final JdbcClient jdbcClient;

    /** 입력이 같고 아직 유효한 캐시. */
    public Optional<CachedExample> findValid(Long memberId, Long policyId, String inputHash, LocalDateTime now) {
        return jdbcClient.sql("""
                        SELECT content_json, cached_until FROM ai_example_cache
                        WHERE member_id = :memberId AND policy_id = :policyId AND input_hash = :hash AND cached_until > :now
                        """)
                .param("memberId", memberId)
                .param("policyId", policyId)
                .param("hash", inputHash)
                .param("now", now)
                .query(CachedExample.class)
                .optional();
    }

    public void save(Long memberId, Long policyId, String inputHash, String contentJson, LocalDateTime cachedUntil) {
        if (update(memberId, policyId, inputHash, contentJson, cachedUntil) > 0) {
            return;
        }
        try {
            jdbcClient.sql("""
                            INSERT INTO ai_example_cache (member_id, policy_id, input_hash, content_json, cached_until)
                            VALUES (:memberId, :policyId, :hash, :content, :cachedUntil)
                            """)
                    .param("memberId", memberId)
                    .param("policyId", policyId)
                    .param("hash", inputHash)
                    .param("content", contentJson)
                    .param("cachedUntil", cachedUntil)
                    .update();
        } catch (DuplicateKeyException e) {
            update(memberId, policyId, inputHash, contentJson, cachedUntil);
        }
    }

    private int update(Long memberId, Long policyId, String inputHash, String contentJson, LocalDateTime cachedUntil) {
        return jdbcClient.sql("""
                        UPDATE ai_example_cache SET input_hash = :hash, content_json = :content, cached_until = :cachedUntil
                        WHERE member_id = :memberId AND policy_id = :policyId
                        """)
                .param("memberId", memberId)
                .param("policyId", policyId)
                .param("hash", inputHash)
                .param("content", contentJson)
                .param("cachedUntil", cachedUntil)
                .update();
    }

    public record CachedExample(String contentJson, LocalDateTime cachedUntil) {
    }
}
