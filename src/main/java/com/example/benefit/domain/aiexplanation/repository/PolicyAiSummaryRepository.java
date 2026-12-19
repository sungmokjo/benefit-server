package com.example.benefit.domain.aiexplanation.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PolicyAiSummaryRepository {

    private final JdbcClient jdbcClient;

    public Optional<PolicyAiSummary> findById(Long policyId) {
        return jdbcClient.sql("SELECT * FROM policy_ai_summaries WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(PolicyAiSummary.class)
                .optional();
    }

    /**
     * 생성 권한을 잡는다. 행이 없거나, 원문이 바뀌었거나, 이전 상태가 재시도 대상(retryBefore 이전 갱신)이면 GENERATING으로 바꾸고 true.
     * 동시에 두 요청이 와도 한쪽만 true를 받는다.
     */
    public boolean claim(Long policyId, String sourceHash, LocalDateTime now, LocalDateTime retryBefore) {
        int updated = jdbcClient.sql("""
                        UPDATE policy_ai_summaries
                        SET source_hash = :hash, status = 'GENERATING', content_json = NULL, failure_detail = NULL,
                            generated_at = NULL, updated_at = :now
                        WHERE policy_id = :policyId
                          AND (source_hash <> :hash
                               OR (status IN ('GENERATING', 'LLM_UNAVAILABLE') AND updated_at < :retryBefore))
                        """)
                .param("policyId", policyId)
                .param("hash", sourceHash)
                .param("now", now)
                .param("retryBefore", retryBefore)
                .update();
        if (updated > 0) {
            return true;
        }
        if (findById(policyId).isPresent()) {
            return false;
        }
        try {
            jdbcClient.sql("""
                            INSERT INTO policy_ai_summaries (policy_id, source_hash, status, updated_at)
                            VALUES (:policyId, :hash, 'GENERATING', :now)
                            """)
                    .param("policyId", policyId)
                    .param("hash", sourceHash)
                    .param("now", now)
                    .update();
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    /** 생성 결과 저장. 그 사이 원문이 바뀌어 다른 해시로 다시 잡혔으면 저장하지 않는다. */
    public void finish(Long policyId, String sourceHash, SummaryStatus status, String contentJson, String failureDetail,
                       LocalDateTime now) {
        jdbcClient.sql("""
                        UPDATE policy_ai_summaries
                        SET status = :status, content_json = :content, failure_detail = :failure,
                            generated_at = :generatedAt, updated_at = :now
                        WHERE policy_id = :policyId AND source_hash = :hash
                        """)
                .param("policyId", policyId)
                .param("hash", sourceHash)
                .param("status", status.name())
                .param("content", contentJson)
                .param("failure", failureDetail)
                .param("generatedAt", status == SummaryStatus.READY ? now : null)
                .param("now", now)
                .update();
    }
}
