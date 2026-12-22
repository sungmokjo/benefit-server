package com.example.benefit.domain.eligibility.entity;

import com.example.benefit.common.enums.MatchStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원별 정책 판정 결과(user_policy_match). 판정할 때마다 덮어쓴다. */
@Getter
@Entity
@Table(name = "user_policy_match")
@IdClass(PolicyMatch.Key.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyMatch {

    @Id
    private Long memberId;

    @Id
    private Long policyId;

    @Enumerated(EnumType.STRING)
    private MatchStatus status;

    /** 근거 목록 JSON. DB 컬럼이 TEXT라 같게 맞춘다(지정이 없으면 테스트 H2가 VARCHAR(255)로 만들어 긴 근거가 저장되지 않는다). */
    @Column(columnDefinition = "TEXT")
    private String reasonsJson;

    /** 판정에 빠진 프로필 필드(쉼표 구분). 없으면 null. DB 컬럼 VARCHAR(500)과 같게 맞춘다. */
    @Column(length = 500)
    private String missingFields;

    private Integer ruleVersion;

    private boolean ruleRecheck;

    private LocalDateTime judgedAt;

    public static PolicyMatch of(Long memberId, Long policyId, MatchStatus status, String reasonsJson,
                                 List<String> missingFields, Integer ruleVersion, boolean ruleRecheck,
                                 LocalDateTime judgedAt) {
        PolicyMatch match = new PolicyMatch();
        match.memberId = memberId;
        match.policyId = policyId;
        match.status = status;
        match.reasonsJson = reasonsJson;
        match.missingFields = missingFields.isEmpty() ? null : String.join(",", missingFields);
        match.ruleVersion = ruleVersion;
        match.ruleRecheck = ruleRecheck;
        match.judgedAt = judgedAt;
        return match;
    }

    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Key implements Serializable {

        private Long memberId;

        private Long policyId;
    }
}
