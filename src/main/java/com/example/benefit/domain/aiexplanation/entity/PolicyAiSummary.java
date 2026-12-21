package com.example.benefit.domain.aiexplanation.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 정책별 AI 설명 캐시 한 행. sourceHash는 원문 + 프롬프트 버전의 해시.
 * 생성 권한(GENERATING)은 조건을 건 수정 쿼리로 잡는다(PolicyAiSummaryRepository).
 */
@Getter
@Entity
@Table(name = "policy_ai_summaries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyAiSummary {

    @Id
    private Long policyId;

    @JdbcTypeCode(SqlTypes.CHAR)
    private String sourceHash;

    @Enumerated(EnumType.STRING)
    private SummaryStatus status;

    private String contentJson;

    private String failureDetail;

    private LocalDateTime generatedAt;

    private LocalDateTime updatedAt;
}
