package com.example.benefit.domain.aiexplanation.entity;

import com.example.benefit.common.crypto.EncryptedTextConverter;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 회원·정책별 AI 예시 캐시. 입력(inputHash)이 같고 cachedUntil 전이면 다시 만들지 않는다. */
@Getter
@Entity
@Table(name = "ai_example_cache")
@IdClass(AiExampleCache.Key.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiExampleCache {

    @Id
    private Long memberId;

    @Id
    private Long policyId;

    @JdbcTypeCode(SqlTypes.CHAR)
    private String inputHash;

    /** 생활 예시(ExampleContent) JSON, 암호화해 저장한다. 검증을 통과한 예시를 만들지 못했으면 JSON null. */
    @Convert(converter = EncryptedTextConverter.class)
    private String contentJson;

    private LocalDateTime cachedUntil;

    public static AiExampleCache of(Long memberId, Long policyId, String inputHash, String contentJson,
                                    LocalDateTime cachedUntil) {
        AiExampleCache cache = new AiExampleCache();
        cache.memberId = memberId;
        cache.policyId = policyId;
        cache.inputHash = inputHash;
        cache.contentJson = contentJson;
        cache.cachedUntil = cachedUntil;
        return cache;
    }

    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Key implements Serializable {

        private Long memberId;

        private Long policyId;
    }
}
