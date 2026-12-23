package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.RuleStatus;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** 승인된 자격 규칙만 판정에 쓴다(검수 전·폐기 규칙은 쓰지 않는다). */
public interface EligibilityRuleRepository extends Repository<EligibilityRule, Long> {

    List<EligibilityRule> findByPolicyIdAndRuleStatusOrderByGroupNoAscSortOrderAscIdAsc(Long policyId, RuleStatus status);

    List<EligibilityRule> findByPolicyIdInAndRuleStatusOrderByGroupNoAscSortOrderAscIdAsc(Collection<Long> policyIds,
                                                                                          RuleStatus status);

    EligibilityRule save(EligibilityRule rule);

    /** 규칙 파일에서 온 승인된 규칙이 있는 정책 ID. */
    @Query("SELECT DISTINCT r.policyId FROM EligibilityRule r WHERE r.ruleStatus = :status AND r.reviewedBy = :reviewedBy")
    List<Long> findPolicyIds(@Param("status") RuleStatus status, @Param("reviewedBy") String reviewedBy);

    default List<EligibilityRule> findApproved(Long policyId) {
        return findByPolicyIdAndRuleStatusOrderByGroupNoAscSortOrderAscIdAsc(policyId, RuleStatus.APPROVED);
    }

    /** 정책 ID → 승인된 규칙(그룹·순서대로). */
    default Map<Long, List<EligibilityRule>> findApproved(Collection<Long> policyIds) {
        return findByPolicyIdInAndRuleStatusOrderByGroupNoAscSortOrderAscIdAsc(policyIds, RuleStatus.APPROVED).stream()
                .collect(Collectors.groupingBy(EligibilityRule::getPolicyId));
    }
}
