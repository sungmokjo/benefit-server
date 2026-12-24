package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 검사를 통과한 정책 하나의 규칙(ADM-01). 정책 하나짜리 파일이나 지역별 묶음 파일에서 읽는다.
 * DB의 정책 번호는 서버마다 달라서, 원천과 원천이 붙인 정책 ID로 정책을 찾는다.
 *
 * @param examples 기대 판정표. 테스트에서만 쓴다
 */
public record RuleFile(CollectionSource source, String sourcePolicyId, String policyName, int version, String sourceUrl,
                       List<Rule> rules, List<Example> examples) {

    /** 정책 하나의 파일 이름. 원천 정책 ID에서 파일 이름에 쓰기 어려운 글자는 _로 바꾼다. */
    public static String fileName(CollectionSource source, String sourcePolicyId) {
        return source + "-" + sourcePolicyId.replaceAll("[^A-Za-z0-9_-]", "_") + ".json";
    }

    /**
     * 판정에 쓸 규칙으로 바꾼다.
     *
     * @param inSource 발췌가 지금 원문에 있는지. 없으면 원문이 바뀐 것이라 재검수 전 표시를 붙인다
     */
    List<EligibilityRule> toRules(Long policyId, Predicate<String> inSource, LocalDateTime appliedAt) {
        return rules.stream()
                .map(rule -> EligibilityRule.fromFile(policyId, rule.groupNo(), rule.groupLogic(), rule.sortOrder(), rule.name(),
                        rule.type(), rule.field(), rule.operator(), rule.value(), rule.unit(), rule.excerpt(), sourceUrl,
                        version, !inSource.test(rule.excerpt()), appliedAt))
                .toList();
    }

    /** 조건 하나. 그룹끼리는 AND로 보므로 '또는' 묶음만 한 그룹이고, 나머지 조건은 저마다 한 그룹이다. */
    record Rule(int groupNo, GroupLogic groupLogic, int sortOrder, String name, ConditionType type, String field,
                RuleOperator operator, String value, String unit, String excerpt) {
    }

    /** 이런 회원이면 이렇게 판정돼야 한다. */
    record Example(Map<String, Object> profile, MatchStatus expected) {
    }
}
