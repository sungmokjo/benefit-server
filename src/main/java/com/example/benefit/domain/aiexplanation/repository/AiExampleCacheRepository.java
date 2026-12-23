package com.example.benefit.domain.aiexplanation.repository;

import com.example.benefit.domain.aiexplanation.entity.AiExampleCache;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface AiExampleCacheRepository extends Repository<AiExampleCache, AiExampleCache.Key> {

    AiExampleCache save(AiExampleCache cache);

    Optional<AiExampleCache> findByMemberIdAndPolicyIdAndInputHashAndCachedUntilAfter(Long memberId, Long policyId,
                                                                                    String inputHash, LocalDateTime now);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE AiExampleCache c SET c.inputHash = :hash, c.contentJson = :content, c.cachedUntil = :cachedUntil
             WHERE c.memberId = :memberId AND c.policyId = :policyId
            """)
    int refresh(@Param("memberId") Long memberId, @Param("policyId") Long policyId, @Param("hash") String inputHash,
                @Param("content") String contentJson, @Param("cachedUntil") LocalDateTime cachedUntil);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM AiExampleCache c WHERE c.cachedUntil <= :now")
    void deleteExpired(@Param("now") LocalDateTime now);

    /** 입력이 같고 아직 유효한 캐시. */
    default Optional<AiExampleCache> findValid(Long memberId, Long policyId, String inputHash, LocalDateTime now) {
        return findByMemberIdAndPolicyIdAndInputHashAndCachedUntilAfter(memberId, policyId, inputHash, now);
    }

    /**
     * 있으면 덮어쓰고 없으면 넣는다. AI 예시 생성은 트랜잭션 밖에서 돌기 때문에, 동시에 처음 넣다 기본 키에 걸려도
     * 그 저장만 롤백되고 다시 덮어쓴다.
     */
    default void upsert(Long memberId, Long policyId, String inputHash, String contentJson, LocalDateTime cachedUntil) {
        if (refresh(memberId, policyId, inputHash, contentJson, cachedUntil) > 0) {
            return;
        }
        try {
            save(AiExampleCache.of(memberId, policyId, inputHash, contentJson, cachedUntil));
        } catch (DataIntegrityViolationException e) {
            refresh(memberId, policyId, inputHash, contentJson, cachedUntil);
        }
    }
}
