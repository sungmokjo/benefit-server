package com.example.benefit.domain.eligibility.entity;

import com.example.benefit.common.crypto.EncryptedTextConverter;
import com.example.benefit.common.enums.MatchStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원별 정책 판정 결과(user_policy_match). 다시 판정해 결과가 달라지면 바꾼다. */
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

    /**
     * 근거 목록 JSON. 회원 상황을 알 수 있는 값이 들어 있어 암호화해 저장한다.
     * DB 컬럼과 같게 맞춘다(지정이 없으면 테스트 H2가 VARCHAR(255)로 만들어 긴 근거가 저장되지 않는다).
     */
    @Convert(converter = EncryptedTextConverter.class)
    @Column(columnDefinition = "MEDIUMTEXT")
    private String reasonsJson;

    /** 판정에 빠진 프로필 필드(쉼표 구분). 없으면 null. DB 컬럼 VARCHAR(500)과 같게 맞춘다. */
    @Column(length = 500)
    private String missingFields;

    private Integer ruleVersion;

    private boolean ruleRecheck;

    /** 지금 결과가 정해진 시각. 다시 판정해도 결과가 같으면 그대로 둔다. */
    private LocalDateTime judgedAt;

    public static PolicyMatch of(Long memberId, Long policyId, MatchStatus status, String reasonsJson,
                                 List<String> missingFields, Integer ruleVersion, boolean ruleRecheck,
                                 LocalDateTime judgedAt) {
        PolicyMatch match = new PolicyMatch();
        match.memberId = memberId;
        match.policyId = policyId;
        match.status = status;
        match.reasonsJson = reasonsJson;
        match.missingFields = joined(missingFields);
        match.ruleVersion = ruleVersion;
        match.ruleRecheck = ruleRecheck;
        match.judgedAt = judgedAt;
        return match;
    }

    /** 다시 판정한 결과로 바꾼다. 전과 같으면 아무것도 바꾸지 않는다. */
    public void rejudge(MatchStatus status, String reasonsJson, List<String> missingFields, Integer ruleVersion,
                        boolean ruleRecheck, LocalDateTime judgedAt) {
        String missing = joined(missingFields);
        if (this.status == status && this.reasonsJson.equals(reasonsJson) && Objects.equals(this.missingFields, missing)
                && Objects.equals(this.ruleVersion, ruleVersion) && this.ruleRecheck == ruleRecheck) {
            return;
        }
        this.status = status;
        this.reasonsJson = reasonsJson;
        this.missingFields = missing;
        this.ruleVersion = ruleVersion;
        this.ruleRecheck = ruleRecheck;
        this.judgedAt = judgedAt;
    }

    private static String joined(List<String> missingFields) {
        return missingFields.isEmpty() ? null : String.join(",", missingFields);
    }

    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Key implements Serializable {

        private Long memberId;

        private Long policyId;
    }
}
