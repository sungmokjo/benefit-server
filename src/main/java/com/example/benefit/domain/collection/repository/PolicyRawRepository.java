package com.example.benefit.domain.collection.repository;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.PolicyRaw;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PolicyRawRepository extends Repository<PolicyRaw, Long> {

    PolicyRaw save(PolicyRaw raw);

    boolean existsBySourceAndSourceIdAndContentHash(CollectionSource source, String sourceId, String contentHash);

    /**
     * 원천 정책 ID별로 새 내용을 마지막으로 쌓은 시각. 하루 호출 한도가 작은 원천(복지로)이
     * 상세를 어떤 순서로 조회할지 정할 때 쓴다(한 번도 못 쌓은 것 → 원천이 고친 것 → 나머지 순환).
     */
    @Query("SELECT new com.example.benefit.domain.collection.repository.LastCollected(r.sourceId, MAX(r.collectedAt))"
            + " FROM PolicyRaw r WHERE r.source = :source GROUP BY r.sourceId")
    List<LastCollected> findLastCollected(@Param("source") CollectionSource source);

    /**
     * 내용이 같은 응답이 이미 있으면 쌓지 않고 false. 수집 실행은 트랜잭션 밖에서 돌기 때문에
     * 동시에 같은 응답을 저장하다 유니크 키에 걸려도 이 한 건만 롤백된다.
     */
    default boolean insertIfNew(CollectionSource source, String sourceId, String runId, String contentHash, String payload,
                                LocalDateTime collectedAt) {
        if (existsBySourceAndSourceIdAndContentHash(source, sourceId, contentHash)) {
            return false;
        }
        try {
            save(PolicyRaw.of(source, sourceId, runId, contentHash, payload, collectedAt));
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;
        }
    }
}
