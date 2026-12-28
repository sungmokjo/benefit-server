package com.example.benefit.domain.comparison.dto;

import com.example.benefit.domain.comparison.entity.RelationStatus;
import com.example.benefit.domain.comparison.entity.RelationType;
import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import java.time.LocalDate;
import java.util.List;

/** API-058 중복 수혜 분석. */
public record DuplicateAnalysisResponse(List<Target> targets, List<Pair> pairs, List<Warning> warnings) {

    /** origin: 수령 중 > 신청 중 > 관심 순. 직접 고른 정책이 목록에 없으면 null. */
    public record Target(Long policyId, String name, PolicyOrigin origin) {
    }

    public record PolicyRef(Long policyId, String name) {
    }

    /** 등록된 관계가 없으면 relationType·relationStatus는 null이고 message가 확인 안내다. 공고에 중복 제한 문장이 있으면 evidenceExcerpt에 준다. */
    public record Pair(PolicyRef policyA, PolicyRef policyB, RelationType relationType, RelationStatus relationStatus,
                       String message, String condition, String evidenceExcerpt, String evidenceUrl, LocalDate evidenceDate) {
    }

    public record Warning(PolicyRef policyA, PolicyRef policyB, String message, String compareUrl) {
    }
}
