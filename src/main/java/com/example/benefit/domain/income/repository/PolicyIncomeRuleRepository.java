package com.example.benefit.domain.income.repository;

import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PolicyIncomeRuleRepository {

    private final JdbcClient jdbcClient;

    public List<PolicyIncomeRule> findByPolicyIds(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql("SELECT * FROM policy_income_rules WHERE policy_id IN (:ids) ORDER BY policy_id, sort_order, id")
                .param("ids", policyIds)
                .query(PolicyIncomeRule.class)
                .list();
    }
}
