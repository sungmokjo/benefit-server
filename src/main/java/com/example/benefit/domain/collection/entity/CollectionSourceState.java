package com.example.benefit.domain.collection.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 수집 원천의 상태와 실행 잠금. runningRunId가 있으면 그 실행이 잠금을 쥐고 있다.
 * 상태는 조건을 건 수정 쿼리로만 바꾼다(CollectionSourceStateRepository).
 */
@Getter
@Entity
@Table(name = "collection_sources")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CollectionSourceState {

    @Id
    @Enumerated(EnumType.STRING)
    private CollectionSource source;

    @Enumerated(EnumType.STRING)
    private SourceStatus sourceStatus;

    private String runningRunId;

    private LocalDateTime lastSuccessAt;
}
