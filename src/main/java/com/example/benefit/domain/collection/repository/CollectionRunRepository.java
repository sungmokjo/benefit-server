package com.example.benefit.domain.collection.repository;

import com.example.benefit.domain.collection.entity.CollectionRun;
import com.example.benefit.domain.collection.entity.RunStatus;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface CollectionRunRepository extends Repository<CollectionRun, String> {

    CollectionRun save(CollectionRun run);

    boolean existsById(String runId);

    @Query("SELECT r.startedAt FROM CollectionRun r WHERE r.runId = :runId")
    Optional<LocalDateTime> findStartedAt(@Param("runId") String runId);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE CollectionRun r
               SET r.status = :status, r.finishedAt = :now, r.fetchedCount = :fetched, r.storedCount = :stored,
                   r.errorMessage = :error
             WHERE r.runId = :runId
            """)
    void finish(@Param("runId") String runId, @Param("status") RunStatus status, @Param("fetched") Integer fetched,
                @Param("stored") Integer stored, @Param("error") String error, @Param("now") LocalDateTime now);
}
