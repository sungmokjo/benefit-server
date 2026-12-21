package com.example.benefit.domain.collection.repository;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.PolicyRaw;
import java.time.LocalDateTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.repository.Repository;

public interface PolicyRawRepository extends Repository<PolicyRaw, Long> {

    PolicyRaw save(PolicyRaw raw);

    boolean existsBySourceAndSourceIdAndContentHash(CollectionSource source, String sourceId, String contentHash);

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
