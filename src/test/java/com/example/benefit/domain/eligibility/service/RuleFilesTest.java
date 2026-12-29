package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.comparison.service.DuplicateLimits;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.service.MemberPolicyJudge.MemberContext;
import com.example.benefit.domain.eligibility.service.RuleFile.Example;
import com.example.benefit.domain.income.dto.PolicyIncomeComparisonResponse.Item;
import com.example.benefit.domain.income.service.PolicyIncomeComparisonService;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.ProfileAttributes;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.followup.FollowUpQuestionCatalog;
import com.example.benefit.support.ApiTestSupport;
import java.io.IOException;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 저장소에 있는 규칙 파일(src/main/resources/rules)을 모두 검사한다(ADM-01). 여기서 실패하면 PR의 CI가 막는다. */
class RuleFilesTest extends ApiTestSupport {

    /** 맞춤 혜택 목록에서 빠지는 상태 */
    private static final MatchStatus[] DROPPED = {MatchStatus.NOT_ELIGIBLE, MatchStatus.PARTIAL};

    @Autowired
    RuleFiles ruleFiles;

    @Autowired
    EligibilityEngine engine;

    @Autowired
    PolicyRepository policyRepository;

    @Autowired
    EligibilityRuleRepository ruleRepository;

    @Autowired
    PolicyIncomeComparisonService incomeComparisonService;

    @Autowired
    ConditionEvaluator evaluator;

    @Autowired
    FollowUpQuestionCatalog questionCatalog;

    @Test
    void 규칙_파일의_형식이_모두_맞다() throws IOException {
        assertThat(ruleFiles.load().broken()).as("위 로그에 파일마다 고칠 곳이 나온다").isEmpty();
    }

    @Test
    void 한_정책의_규칙은_한_곳에만_있다() throws IOException {
        Map<String, Long> counts = ruleFiles.load().files().stream()
                .collect(Collectors.groupingBy(file -> file.source() + " " + file.sourcePolicyId(), Collectors.counting()));
        assertThat(counts).isNotEmpty();
        assertThat(counts.entrySet()).filteredOn(entry -> entry.getValue() > 1).isEmpty();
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
                MatchStatus status = engine.judge(policy, rules,
                        new MemberContext(1L, profile(example.profile()), DuplicateLimits.NONE, questionCatalog.fields()), NOW).status();
                // 규칙 파일은 회원이 답할 것이 남았는지 나누지 않고, 확인할 것이 남았으면 모두 NEEDS_INFO로 적는다
                softly.assertThat(status == MatchStatus.NOTICE_CHECK ? MatchStatus.NEEDS_INFO : status)
                        .as("%s %s(%s) %s", file.source(), file.sourcePolicyId(), file.policyName(), example.profile())
                        .isEqualTo(example.expected());
            }
        }
        softly.assertAll();
    }

    /** 원문을 조건으로 옮길 때 잘못 빠졌던 회원들. 기대 판정표는 규칙과 함께 쓰므로 옮겨 쓴 사람의 오해를 잡지 못한다. */
    @Test
    void 받을_수_있는_회원을_빼지_않는다() throws IOException {
        Map<String, Object> pregnant = Map.of("age", 31, "gender", "FEMALE", "maritalStatus", "MARRIED", "childCount", 0,
                "pregnancyStatus", "PREGNANT");
        Map<String, Object> newborn = Map.of("age", 31, "gender", "FEMALE", "maritalStatus", "MARRIED", "childCount", 0,
                "pregnancyStatus", "AFTER_BIRTH");
        Map<String, Object> grownUpChild = Map.of("age", 62, "gender", "FEMALE", "maritalStatus", "MARRIED", "childCount", 2,
                "youngestChildAge", 33, "pregnancyStatus", "NONE");
        SoftAssertions softly = new SoftAssertions();
        // 출산 지원금: 첫아이를 임신했거나 막 낳은 회원
        softly.assertThat(judge("GOV24 323000000117", pregnant)).isNotIn(DROPPED);
        softly.assertThat(judge("GOV24 323000000117", newborn)).isNotIn(DROPPED);
        // 손주를 돌보는 조부모, 산모를 돕는 건강관리사, 돌봄방을 여는 단체: 자기 자녀의 나이와 관계없다
        softly.assertThat(judge("GOV24 650000001139", grownUpChild)).isNotIn(DROPPED);
        softly.assertThat(judge("GOV24 493000000152", grownUpChild)).isNotIn(DROPPED);
        softly.assertThat(judge("GOV24 154300000056", grownUpChild)).isNotIn(DROPPED);
        // 학교에 다니면 만 22세까지인 한부모가족, 24세까지 받는 고립 청소년의 부모
        softly.assertThat(judge("BOKJIRO_LOCAL WLF00002335", Map.of("householdType", "SINGLE_PARENT", "childCount", 1,
                "youngestChildAge", 20, "age", 48))).isNotIn(DROPPED);
        softly.assertThat(judge("GOV24 138300000054", Map.of("childCount", 1, "youngestChildAge", 22, "age", 50))).isNotIn(DROPPED);
        // 의료급여와 교육급여를 처음 신청하는 사람은 아직 수급자가 아니다
        softly.assertThat(judge("GOV24 999000000043", Map.of("welfareStatus", "NONE"))).isNotIn(DROPPED);
        softly.assertThat(judge("GOV24 374000000109", Map.of("welfareStatus", "NONE", "childCount", 1, "youngestChildAge", 9)))
                .isNotIn(DROPPED);
        softly.assertAll();
    }

    /** 위 정책들도 대상이 아닌 회원에게는 나오지 않아야 한다. */
    @Test
    void 대상이_아닌_회원에게는_보여_주지_않는다() throws IOException {
        SoftAssertions softly = new SoftAssertions();
        softly.assertThat(judge("GOV24 323000000117", Map.of("childCount", 0, "pregnancyStatus", "NONE"))).isIn(DROPPED);
        // '만 24세 이하'는 자녀가 아니라 산모의 나이다
        softly.assertThat(judge("GOV24 472000000114", Map.of("childCount", 1, "youngestChildAge", 15, "pregnancyStatus", "NONE")))
                .isIn(DROPPED);
        softly.assertThat(judge("BOKJIRO_LOCAL WLF00002335", Map.of("householdType", "SINGLE_PARENT", "childCount", 1,
                "youngestChildAge", 25, "age", 48))).isIn(DROPPED);
        softly.assertAll();
    }

    /** 소득을 본다는 글이 있는데 소득 항목으로 적지 않으면 비교표에 '소득 기준 없음'으로 나온다. */
    @Test
    void 소득을_보는_정책은_소득_항목을_남긴다() throws IOException {
        for (String policy : List.of("GOV24 137100000034", "BOKJIRO_LOCAL WLF00000536")) {
            assertThat(file(policy).toRules(0L, excerpt -> true, NOW)).as(policy).extracting(EligibilityRule::getProfileField)
                    .containsAnyElementsOf(ConditionEvaluator.INCOME_FIELDS);
        }
    }

    private MatchStatus judge(String policyKey, Map<String, Object> answers) throws IOException {
        long policyId = insertPolicy(policyKey);
        jdbcClient.sql("UPDATE policies SET apply_always_open = TRUE WHERE id = :id").param("id", policyId).update();
        return engine.judge(policyRepository.getById(policyId), file(policyKey).toRules(policyId, excerpt -> true, NOW),
                new MemberContext(1L, profile(answers), DuplicateLimits.NONE, questionCatalog.fields()), NOW).status();
    }

    private RuleFile file(String policyKey) throws IOException {
        return ruleFiles.load().files().stream().filter(file -> policyKey.equals(file.source() + " " + file.sourcePolicyId()))
                .findFirst().orElseThrow();
    }

    /** 질문이 없는 항목은 회원에게 물을 수 없다. 규칙에 쓰면 답하면 풀릴 정책이 '공고 확인 필요'로 남는다. */
    @Test
    void 규칙이_묻는_프로필_항목에는_모두_보완_질문이_있다() throws IOException {
        Set<String> asked = ruleFiles.load().files().stream()
                .flatMap(file -> file.toRules(0L, excerpt -> true, NOW).stream())
                .map(rule -> evaluator.evaluate(rule, new MemberProfile(null, Map.of()), NOW.toLocalDate()).missingField())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        assertThat(asked).isNotEmpty();
        assertThat(questionCatalog.fields()).containsAll(asked);
    }

    /**
     * 소득 비교(API-033)는 내 값과 비율을 보여주려고 따로 계산하므로, 판정과 답이 갈리지 않는지 실제 규칙으로 맞춰 본다.
     * 정책이 수천 건이라 소득 조건의 모양(항목·기준·또는 묶음)이 같은 정책은 하나만 본다.
     */
    @Test
    void 소득_비교가_판정과_같은_답을_낸다() throws IOException {
        Map<Long, List<EligibilityRule>> rules = new LinkedHashMap<>();
        Set<List<String>> shapes = new HashSet<>();
        for (RuleFile file : ruleFiles.load().files()) {
            if (!shapes.add(incomeShape(file.toRules(0L, excerpt -> true, NOW)))) {
                continue;
            }
            long policyId = insertPolicy(file.policyName());
            rules.put(policyId, file.toRules(policyId, excerpt -> true, NOW).stream().map(ruleRepository::save).toList());
        }
        List<Long> policyIds = List.copyOf(rules.keySet());
        SoftAssertions softly = new SoftAssertions();
        for (Map<String, Object> answers : List.<Map<String, Object>>of(
                Map.of(),
                Map.of("age", 25, "householdSize", 1, "householdMonthlyIncome", 1_000_000),
                Map.of("age", 25, "householdSize", 1, "householdMonthlyIncome", 9_000_000, "recognizedIncome", 9_000_000),
                Map.of("age", 45, "householdSize", 1, "householdMonthlyIncome", 9_000_000),
                Map.of("householdSize", 1, "householdMonthlyIncome", 9_000_000),
                Map.of("age", 45, "householdSize", 4, "householdMonthlyIncome", 3_200_000, "recognizedIncome", 1_000_000),
                Map.of("age", 30, "householdMonthlyIncome", 3_200_000, "kosafBracket", "DA"),
                Map.of("age", 45, "householdSize", 4, "householdMonthlyIncome", 3_200_000, "welfareStatus", "NEAR_POOR"),
                Map.of("age", 45, "householdSize", 4, "householdMonthlyIncome", 9_000_000, "welfareStatus", "NONE"),
                Map.of("householdSize", 1, "recognizedIncome", 2_000_000, "welfareStatus", "LIVELIHOOD_OR_MEDICAL"))) {
            MemberProfile profile = profile(answers);
            given(memberProfileReader.read(1L)).willReturn(Optional.of(profile));
            for (int from = 0; from < policyIds.size(); from += 20) {
                String ids = policyIds.subList(from, Math.min(from + 20, policyIds.size())).stream().map(String::valueOf)
                        .collect(Collectors.joining(","));
                incomeComparisonService.compare(1L, ids).items().stream().collect(Collectors.groupingBy(Item::policyId))
                        .forEach((policyId, items) -> softly.assertThat(combine(items))
                                .as("%s %s", items.getFirst().name(), answers)
                                .isEqualTo(judgedIncome(rules.get(policyId), profile)));
            }
        }
        softly.assertAll();
    }

    /** 판정에서 소득 조건이 든 묶음만 본 결과. 소득 조건이 없으면 충족. */
    private String judgedIncome(List<EligibilityRule> rules, MemberProfile profile) {
        List<EligibilityRule> income = incomeRules(rules);
        return income.isEmpty() ? "PASS" : engine.combine(income, profile, NOW.toLocalDate()).name();
    }

    /** 소득 조건과, 그 조건과 '또는'으로 묶인 다른 조건. */
    private static List<EligibilityRule> incomeRules(List<EligibilityRule> rules) {
        Set<Integer> groups = rules.stream().filter(rule -> ConditionEvaluator.INCOME_FIELDS.contains(rule.getProfileField()))
                .map(EligibilityRule::getGroupNo).collect(Collectors.toSet());
        return rules.stream().filter(rule -> groups.contains(rule.getGroupNo())).toList();
    }

    private static List<String> incomeShape(List<EligibilityRule> rules) {
        List<EligibilityRule> income = incomeRules(rules);
        int first = income.stream().mapToInt(EligibilityRule::getGroupNo).min().orElse(0);
        return income.stream().map(rule -> String.join(" ", String.valueOf(rule.getGroupNo() - first), rule.getGroupLogic().name(),
                rule.getProfileField(), rule.getRuleOperator().name(), String.valueOf(rule.getRuleValue()),
                String.valueOf(rule.getUnit()))).toList();
    }

    private static String combine(List<Item> items) {
        List<String> results = items.stream().map(item -> item.result().name()).toList();
        return results.contains("FAIL") ? "FAIL" : results.contains("UNKNOWN") ? "UNKNOWN" : "PASS";
    }

    /** 기대 판정표의 회원 정보. 나이와 막내 나이는 오늘 그 나이인 생년월로, 소득은 정확한 금액으로 바꾼다. */
    private static MemberProfile profile(Map<String, Object> answers) {
        Map<String, Object> attributes = new HashMap<>(answers);
        toBirthYearMonth(attributes, ConditionEvaluator.AGE, ProfileAttributes.BIRTH_YEAR_MONTH);
        toBirthYearMonth(attributes, ConditionEvaluator.YOUNGEST_CHILD_AGE, ConditionEvaluator.YOUNGEST_CHILD_BIRTH);
        String bracket = (String) answers.get(ConditionEvaluator.KOSAF_BRACKET);
        return new MemberProfile((String) answers.get(ConditionEvaluator.SIGUNGU_CODE), attributes,
                (Integer) answers.get(ConditionEvaluator.HOUSEHOLD_SIZE), amount(answers.get(ConditionEvaluator.MONTHLY_INCOME)),
                amount(answers.get(ConditionEvaluator.RECOGNIZED_INCOME)), bracket == null ? null : KosafBracket.valueOf(bracket));
    }

    private static void toBirthYearMonth(Map<String, Object> attributes, String ageField, String birthField) {
        Integer age = (Integer) attributes.remove(ageField);
        if (age != null) {
            attributes.put(birthField, YearMonth.from(NOW).minusYears(age).toString());
        }
    }

    private static AmountAnswer amount(Object won) {
        return won == null ? null : AmountAnswer.exact(((Integer) won).longValue());
    }
}
