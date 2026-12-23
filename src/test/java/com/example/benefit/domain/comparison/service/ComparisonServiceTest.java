package com.example.benefit.domain.comparison.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.income.dto.IncomeCheckResult;
import org.junit.jupiter.api.Test;

class ComparisonServiceTest {

    @Test
    void 소득_대조_결과를_같은_뜻의_조건_결과로_바꾼다() {
        assertThat(ComparisonService.toRuleResult(IncomeCheckResult.PASS)).isEqualTo(RuleResult.PASS);
        assertThat(ComparisonService.toRuleResult(IncomeCheckResult.FAIL)).isEqualTo(RuleResult.FAIL);
        assertThat(ComparisonService.toRuleResult(IncomeCheckResult.UNKNOWN)).isEqualTo(RuleResult.UNKNOWN);
    }
}
