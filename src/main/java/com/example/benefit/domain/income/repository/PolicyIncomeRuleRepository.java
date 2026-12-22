package com.example.benefit.domain.income.repository;

import com.example.benefit.domain.income.entity.PolicyIncomeRule;
import java.util.Collection;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface PolicyIncomeRuleRepository extends Repository<PolicyIncomeRule, Long> {

    List<PolicyIncomeRule> findByPolicyIdInOrderByPolicyIdAscSortOrderAscIdAsc(Collection<Long> policyIds);

    default List<PolicyIncomeRule> findByPolicyIds(Collection<Long> policyIds) {
        return policyIds.isEmpty() ? List.of() : findByPolicyIdInOrderByPolicyIdAscSortOrderAscIdAsc(policyIds);
    }
}
