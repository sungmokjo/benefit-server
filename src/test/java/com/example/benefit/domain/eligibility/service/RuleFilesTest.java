package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.service.RuleFile.Example;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.ProfileAttributes;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.support.ApiTestSupport;
import java.io.IOException;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 저장소에 있는 규칙 파일(src/main/resources/rules)을 모두 검사한다(ADM-01). 여기서 실패하면 PR의 CI가 막는다. */
class RuleFilesTest extends ApiTestSupport {

    @Autowired
    RuleFiles ruleFiles;

    @Autowired
    EligibilityEngine engine;

    @Autowired
    PolicyRepository policyRepository;

    @Test
    void 규칙_파일의_형식이_모두_맞다() throws IOException {
        assertThat(ruleFiles.load().broken()).as("위 로그에 파일마다 고칠 곳이 나온다").isEmpty();
    }

    @Test
    void 규칙_파일의_기대_판정표대로_판정된다() throws IOException {
        long policyId = insertPolicy("늘 신청할 수 있는 전국 정책");
        jdbcClient.sql("UPDATE policies SET apply_always_open = TRUE WHERE id = :id").param("id", policyId).update();
        Policy policy = policyRepository.getById(policyId);
        SoftAssertions softly = new SoftAssertions();
        for (RuleFile file : ruleFiles.load().files()) {
            List<EligibilityRule> rules = file.toRules(policyId, excerpt -> true, NOW);
            for (Example example : file.examples()) {
                softly.assertThat(engine.judge(policy, rules, profile(example.profile()), false, NOW).status())
                        .as("%s %s(%s) %s", file.source(), file.sourcePolicyId(), file.policyName(), example.profile())
                        .isEqualTo(example.expected());
            }
        }
        softly.assertAll();
    }

    /** 기대 판정표의 회원 정보. 나이는 오늘 그 나이인 생년월로, 소득은 정확한 금액으로 바꾼다. */
    private static MemberProfile profile(Map<String, Object> answers) {
        Map<String, Object> attributes = new HashMap<>(answers);
        Integer age = (Integer) attributes.remove(ConditionEvaluator.AGE);
        if (age != null) {
            attributes.put(ProfileAttributes.BIRTH_YEAR_MONTH, YearMonth.from(NOW).minusYears(age).toString());
        }
        String bracket = (String) answers.get(ConditionEvaluator.KOSAF_BRACKET);
        return new MemberProfile((String) answers.get(ConditionEvaluator.SIGUNGU_CODE), attributes,
                (Integer) answers.get(ConditionEvaluator.HOUSEHOLD_SIZE), amount(answers.get(ConditionEvaluator.MONTHLY_INCOME)),
                amount(answers.get(ConditionEvaluator.RECOGNIZED_INCOME)), bracket == null ? null : KosafBracket.valueOf(bracket));
    }

    private static AmountAnswer amount(Object won) {
        return won == null ? null : AmountAnswer.exact(((Integer) won).longValue());
    }
}
