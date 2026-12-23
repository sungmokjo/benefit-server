package com.example.benefit.domain.collection.dto;

import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.collection.entity.CollectionRun;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.entity.RunStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 최근 수집 실행.
 *
 * @param items 최근에 시작한 것부터. 운영자가 돌린 수집과 매일 새벽 자동 수집이 함께 있다
 */
public record CollectionRunListResponse(List<Item> items) {

    /**
     * @param source       수집 원천
     * @param mode         수집 방식
     * @param since        이 날짜 뒤에 바뀐 것만 받았다. 전체를 받았으면 null
     * @param status       RUNNING이면 아직 수집 중. 서버가 꺼져 끊긴 수집은 잠금이 풀리는 6시간 뒤부터 FAILED로 준다
     * @param startedAt    시작한 시각
     * @param finishedAt   끝난 시각. 수집 중이거나 도중에 끊겼으면 null
     * @param fetchedCount 원천에서 받은 건수. 성공했을 때만 있다
     * @param storedCount  받은 것 가운데 새롭거나 내용이 바뀌어 저장한 건수. 성공했을 때만 있다
     * @param errorMessage 실패한 까닭. 실패했을 때만 있다
     */
    public record Item(
            String runId,
            CollectionSource source,
            RunMode mode,
            LocalDate since,
            RunStatus status,
            OffsetDateTime startedAt,
            OffsetDateTime finishedAt,
            Integer fetchedCount,
            Integer storedCount,
            String errorMessage) {

        public static Item from(CollectionRun run) {
            return of(run, run.getStatus(), run.getErrorMessage());
        }

        /** 아직 수집 중으로 적혀 있지만 도중에 끊긴 실행. */
        public static Item interrupted(CollectionRun run, String reason) {
            return of(run, RunStatus.FAILED, reason);
        }

        private static Item of(CollectionRun run, RunStatus status, String errorMessage) {
            return new Item(run.getRunId(), run.getSource(), run.getRunMode(), run.getSinceDate(), status,
                    KoreanTime.toOffset(run.getStartedAt()), KoreanTime.toOffset(run.getFinishedAt()),
                    run.getFetchedCount(), run.getStoredCount(), errorMessage);
        }
    }
}
