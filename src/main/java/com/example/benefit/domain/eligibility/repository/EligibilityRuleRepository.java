package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 승인된 자격 규칙만 읽는다(검수 전·폐기 규칙은 판정에 쓰지 않는다). */
@Repository
@RequiredArgsConstructor
public class EligibilityRuleRepository {

    private static final String SELECT_APPROVED = """
            SELECT id, policy_id, group_no, group_logic, sort_order, condition_name, condition_type, profile_field,
                   rule_operator, rule_value, unit, criterion_text, source_excerpt, source_url, rule_version, recheck_required
            FROM eligibility_rules
            WHERE rule_status = 'APPROVED'
            """;

    private final JdbcClient jdbcClient;

    public List<EligibilityRule> findApproved(Long policyId) {
        return jdbcClient.sql(SELECT_APPROVED + " AND policy_id = :policyId ORDER BY group_no, sort_order, id")
                .param("policyId", policyId)
                .query(EligibilityRule.class)
                .list();
    }

    /** 정책 ID → 승인된 규칙(그룹·순서대로). */
    public Map<Long, List<EligibilityRule>> findAllApproved() {
        return jdbcClient.sql(SELECT_APPROVED + " ORDER BY policy_id, group_no, sort_order, id")
                .query(EligibilityRule.class)
                .list()
                .stream()
                .collect(Collectors.groupingBy(EligibilityRule::policyId));
    }
}
