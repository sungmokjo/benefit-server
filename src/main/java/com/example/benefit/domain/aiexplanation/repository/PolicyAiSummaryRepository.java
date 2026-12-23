package com.example.benefit.domain.aiexplanation.repository;

import com.example.benefit.domain.aiexplanation.entity.PolicyAiSummary;
import com.example.benefit.domain.aiexplanation.entity.SummaryStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface PolicyAiSummaryRepository extends Repository<PolicyAiSummary, Long> {

    Optional<PolicyAiSummary> findById(Long policyId);

    /** 만들다 멈췄거나 실패해 다시 시도할 때가 된 정책. */
    @Query("""
            SELECT s.policyId FROM PolicyAiSummary s
             WHERE s.status IN :retryable AND s.updatedAt < :retryBefore
             ORDER BY s.updatedAt
            """)
    List<Long> findUnfinished(@Param("retryable") Collection<SummaryStatus> retryable,
                              @Param("retryBefore") LocalDateTime retryBefore);

    /** 지금 신청할 수 있고 마감일이 있는 정책(마감이 가까운 순). */
    @Query("""
            SELECT p.id FROM Policy p
             WHERE p.applyEndAt >= :now AND (p.applyStartAt IS NULL OR p.applyStartAt <= :now)
             ORDER BY p.applyEndAt, p.id
            """)
    List<Long> findOpenPolicies(@Param("now") LocalDateTime now);

    /** 원문이 바뀌었거나, 이전 생성이 멈췄거나 실패해 다시 시도할 때가 된 행을 GENERATING으로 되돌린다. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE PolicyAiSummary s
               SET s.sourceHash = :hash, s.status = :generating, s.contentJson = NULL, s.failureDetail = NULL,
                   s.generatedAt = NULL, s.updatedAt = :now
             WHERE s.policyId = :policyId
               AND (s.sourceHash <> :hash OR (s.status IN :retryable AND s.updatedAt < :retryBefore))
            """)
    int reclaim(@Param("policyId") Long policyId, @Param("hash") String sourceHash,
                @Param("generating") SummaryStatus generating, @Param("retryable") Collection<SummaryStatus> retryable,
                @Param("now") LocalDateTime now, @Param("retryBefore") LocalDateTime retryBefore);

    /**
     * 행이 없을 때만 GENERATING으로 넣는다. 넣었으면 1, 이미 있으면 0.
     * 이 메서드는 요청 트랜잭션 안에서 불린다. JPA로 저장하다 기본 키 충돌이 나면 그 트랜잭션 전체가 롤백되므로,
     * 충돌을 오류 없이 0건으로 돌려주는 INSERT IGNORE를 쓴다(JPQL에는 INSERT가 없다).
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT IGNORE INTO policy_ai_summaries (policy_id, source_hash, status, updated_at)
            VALUES (:policyId, :hash, 'GENERATING', :now)
            """)
    int insertGeneratingIfAbsent(@Param("policyId") Long policyId, @Param("hash") String sourceHash,
                                 @Param("now") LocalDateTime now);

    /** 생성 결과 저장. 그 사이 원문이 바뀌어 다른 해시로 다시 잡혔으면 저장하지 않는다. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE PolicyAiSummary s
               SET s.status = :status, s.contentJson = :content, s.failureDetail = :failure,
                   s.generatedAt = :generatedAt, s.updatedAt = :now
             WHERE s.policyId = :policyId AND s.sourceHash = :hash
            """)
    void saveResult(@Param("policyId") Long policyId, @Param("hash") String sourceHash, @Param("status") SummaryStatus status,
                    @Param("content") String contentJson, @Param("failure") String failureDetail,
                    @Param("generatedAt") LocalDateTime generatedAt, @Param("now") LocalDateTime now);

    /**
     * 생성 권한을 잡는다. 행이 없거나, 원문이 바뀌었거나, 이전 상태가 재시도 대상(retryBefore 이전 갱신)이면 GENERATING으로 바꾸고 true.
     * 동시에 두 요청이 와도 한쪽만 true를 받는다.
     */
    default boolean claim(Long policyId, String sourceHash, LocalDateTime now, LocalDateTime retryBefore) {
        if (reclaim(policyId, sourceHash, SummaryStatus.GENERATING,
                List.of(SummaryStatus.GENERATING, SummaryStatus.LLM_UNAVAILABLE), now, retryBefore) > 0) {
            return true;
        }
        return insertGeneratingIfAbsent(policyId, sourceHash, now) > 0;
    }

    default void finish(Long policyId, String sourceHash, SummaryStatus status, String contentJson, String failureDetail,
                        LocalDateTime now) {
        saveResult(policyId, sourceHash, status, contentJson, failureDetail, status == SummaryStatus.READY ? now : null, now);
    }
}
