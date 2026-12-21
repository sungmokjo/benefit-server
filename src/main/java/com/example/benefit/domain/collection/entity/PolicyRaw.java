package com.example.benefit.domain.collection.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 수집한 원천 응답 원문. 같은 정책이라도 내용(해시)이 바뀔 때만 새로 쌓는다. */
@Getter
@Entity
@Table(name = "policy_raw")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyRaw {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private CollectionSource source;

    private String sourceId;

    private String runId;

    @JdbcTypeCode(SqlTypes.CHAR)
    private String contentHash;

    private String payload;

    private LocalDateTime collectedAt;

    public static PolicyRaw of(CollectionSource source, String sourceId, String runId, String contentHash, String payload,
                               LocalDateTime collectedAt) {
        PolicyRaw raw = new PolicyRaw();
        raw.source = source;
        raw.sourceId = sourceId;
        raw.runId = runId;
        raw.contentHash = contentHash;
        raw.payload = payload;
        raw.collectedAt = collectedAt;
        return raw;
    }
}
