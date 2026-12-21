package com.example.benefit.domain.collection.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 수집 실행 한 번. 끝나면 결과(건수·오류)를 남긴다. */
@Getter
@Entity
@Table(name = "collection_runs")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CollectionRun {

    @Id
    private String runId;

    @Enumerated(EnumType.STRING)
    private CollectionSource source;

    @Enumerated(EnumType.STRING)
    private RunMode runMode;

    private LocalDate sinceDate;

    @Enumerated(EnumType.STRING)
    private RunStatus status;

    private String requestedBy;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    private Integer fetchedCount;

    private Integer storedCount;

    private String errorMessage;

    public static CollectionRun start(String runId, CollectionSource source, RunMode mode, LocalDate since,
                                      String requestedBy, LocalDateTime startedAt) {
        CollectionRun run = new CollectionRun();
        run.runId = runId;
        run.source = source;
        run.runMode = mode;
        run.sinceDate = since;
        run.status = RunStatus.RUNNING;
        run.requestedBy = requestedBy;
        run.startedAt = startedAt;
        return run;
    }
}
