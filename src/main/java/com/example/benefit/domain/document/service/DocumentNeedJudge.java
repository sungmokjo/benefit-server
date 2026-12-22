package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.entity.PolicyDocument;
import com.example.benefit.domain.profile.dto.MemberProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 정책 서류가 회원에게 필요한지 판단한다(DOC-01 '내게 필요', DOC-02 빠진 서류).
 * 필수는 필요, 선택은 불필요. 조건부는 규칙을 프로필과 비교해 '해당 안 됨'이 확실할 때만 불필요로 본다
 * (규칙이 없거나 프로필 값을 모르면 놓치지 않도록 필요로 본다).
 */
@Component
@RequiredArgsConstructor
public class DocumentNeedJudge {

    private final ConditionRuleCodec conditionRuleCodec;

    /** @param profile 회원 프로필. 없으면 null */
    public boolean needs(PolicyDocument document, MemberProfile profile) {
        return switch (document.getRequirement()) {
            case REQUIRED -> true;
            case OPTIONAL -> false;
            case CONDITIONAL -> conditionRuleCodec.ruleOf(document)
                    .filter(rule -> profile != null)
                    .map(rule -> ConditionRuleEvaluator.evaluate(rule, profile.attributes()) != RuleOutcome.NO_MATCH)
                    .orElse(true);
        };
    }
}
