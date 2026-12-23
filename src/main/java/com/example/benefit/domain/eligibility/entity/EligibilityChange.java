package com.example.benefit.domain.eligibility.entity;

import com.example.benefit.common.crypto.EncryptedTextConverter;
import com.example.benefit.common.enums.MatchStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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

/** 판정 변경 이력 한 건(ELG-01). 이전 판정과 상태가 달라졌을 때만 남는다. */
@Getter
@Entity
@Table(name = "eligibility_changes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EligibilityChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long memberId;

    private Long policyId;

    @Enumerated(EnumType.STRING)
    private MatchStatus fromStatus;

    @Enumerated(EnumType.STRING)
    private MatchStatus toStatus;

    /** 바뀐 상태를 만든 조건 문장(암호화해 저장). 모집 예정·신청 기간 종료·신청 가능성 높음처럼 상태 자체가 이유면 null */
    @Convert(converter = EncryptedTextConverter.class)
    @Column(columnDefinition = "TEXT")
    private String reasonSentence;

    /** 다시 판정한 계기(판정 작업의 trigger_reason, 상세 조회면 POLICY_VIEW) */
    private String triggerReason;

    private LocalDateTime changedAt;

    public static EligibilityChange of(Long memberId, Long policyId, MatchStatus fromStatus, MatchStatus toStatus,
                                       String reasonSentence, String triggerReason, LocalDateTime changedAt) {
        EligibilityChange change = new EligibilityChange();
        change.memberId = memberId;
        change.policyId = policyId;
        change.fromStatus = fromStatus;
        change.toStatus = toStatus;
        change.reasonSentence = reasonSentence;
        change.triggerReason = triggerReason;
        change.changedAt = changedAt;
        return change;
    }
}
