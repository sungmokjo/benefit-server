package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import com.example.benefit.domain.eligibility.service.RuleFile.Rule;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

class RuleFileReaderTest {

    private static final String FILE = "YOUTH_CENTER-P1.json";
    private static final String VALID = """
            {
              "source": "YOUTH_CENTER",
              "sourcePolicyId": "P1",
              "policyName": "청년 월세 지원",
              "version": 2,
              "sourceUrl": "https://www.youthcenter.go.kr/P1",
              "rules": { "logic": "AND", "conditions": [
                { "field": "age", "operator": "BETWEEN", "value": [19, 39], "core": true, "excerpt": "만 19~39세" },
                { "logic": "OR", "conditions": [
                  { "field": "employmentStatus", "operator": "EQ", "value": "SEEKING", "core": true, "excerpt": "미취업자" },
                  { "field": "enrollmentStatus", "operator": "IN", "value": ["ENROLLED", "ON_LEAVE"], "core": true, "excerpt": "대학생" }
                ] },
                { "name": "소득", "field": "householdMonthlyIncome", "operator": "LTE", "value": 150, "unit": "MEDIAN_PERCENT", "refYear": 2027, "core": false, "excerpt": "기준중위소득 150% 이하" },
                { "field": "homeless", "operator": "EQ", "value": true, "core": true, "excerpt": "무주택" }
              ] },
              "unstructured": [
                { "excerpt": "타 주거지원 수혜자 제외", "note": "기관 확인 필요" },
                { "name": "재산", "field": "recognizedIncome", "excerpt": "재산가액 1억 이하", "note": "재산 입력이 없음" }
              ],
              "examples": [
                { "profile": { "age": 25, "employmentStatus": "SEEKING", "homeless": true }, "expected": "NEEDS_INFO" },
                { "profile": { "age": 45 }, "expected": "NOT_ELIGIBLE" }
              ]
            }
            """;

    private final RuleFileReader reader = new RuleFileReader(JsonMapper.builder().build());

    @Test
    void 조건마다_한_그룹이고_또는_묶음만_같은_그룹이다() {
        RuleFile file = reader.read(FILE, VALID).getFirst();

        assertThat(file.source()).isEqualTo(CollectionSource.YOUTH_CENTER);
        assertThat(file.version()).isEqualTo(2);
        assertThat(file.rules()).containsExactly(
                new Rule(1, GroupLogic.AND, 0, "나이", ConditionType.CORE, "age", RuleOperator.BETWEEN, "19,39", null, "만 19~39세"),
                new Rule(2, GroupLogic.OR, 0, "취업 상태", ConditionType.CORE, "employmentStatus", RuleOperator.EQ, "SEEKING", null, "미취업자"),
                new Rule(2, GroupLogic.OR, 1, "재학 상태", ConditionType.CORE, "enrollmentStatus", RuleOperator.IN, "ENROLLED,ON_LEAVE", null, "대학생"),
                new Rule(3, GroupLogic.AND, 0, "소득", ConditionType.EXTRA, "householdMonthlyIncome", RuleOperator.LTE, "150",
                        "MEDIAN_PERCENT_2027", "기준중위소득 150% 이하"),
                new Rule(4, GroupLogic.AND, 0, "무주택 여부", ConditionType.CORE, "homeless", RuleOperator.EQ, "true", null, "무주택"),
                new Rule(5, GroupLogic.AND, 0, "그 밖의 조건", ConditionType.EXTRA, EligibilityRule.NO_FIELD, RuleOperator.UNSTRUCTURED,
                        null, null, "타 주거지원 수혜자 제외"),
                new Rule(6, GroupLogic.AND, 0, "재산", ConditionType.EXTRA, "recognizedIncome", RuleOperator.UNSTRUCTURED,
                        null, null, "재산가액 1억 이하"));
        assertThat(file.examples()).extracting(RuleFile.Example::expected)
                .containsExactly(MatchStatus.NEEDS_INFO, MatchStatus.NOT_ELIGIBLE);
    }

    /** 유효한 파일에서 한 군데만 바꿔, 그 문제 하나만 나오는지 본다. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "excerpt": "만 19~39세"                | "excerpt": " "                        | rules.conditions[0].excerpt
            "field": "age"                         | "field": "assetRange"                 | rules.conditions[0].field
            "field": "age", "operator": "BETWEEN", "value": [19, 39] | "field": "youngestChildAge", "operator": "GTE", "value": 19 | rules.conditions[0].operator
            "operator": "BETWEEN"                  | "operator": "NE"                      | rules.conditions[0].operator
            "value": [19, 39]                      | "value": [39, 19]                     | rules.conditions[0].value
            "value": [19, 39]                      | "value": ["19", "39"]                 | rules.conditions[0].value
            "value": [19, 39]                      | "value": 19                           | rules.conditions[0].value
            "value": "SEEKING"                     | "value": "JOBLESS"                    | rules.conditions[1].conditions[0].value
            "core": true, "excerpt": "대학생"       | "core": false, "excerpt": "대학생"     | rules.conditions[1]: 한 묶음의 core
            "core": true, "excerpt": "무주택"       | "excerpt": "무주택"                    | rules.conditions[3].core
            "homeless", "operator": "EQ", "value": true | "homeless", "operator": "EQ", "value": "true" | rules.conditions[3].value
            "unit": "MEDIAN_PERCENT", "refYear"    | "unit": "WON", "refYear"              | rules.conditions[2].unit
            "excerpt": "만 19~39세"                | "excerpt": "만 19~39세", "refYear": 2027 | rules.conditions[0]: unit과 refYear
            "logic": "OR"                          | "logic": "AND"                        | rules.conditions[1].logic
            "logic": "AND"                         | "logic": "OR"                         | rules.logic
            "version": 2                           | "version": 0                          | version
            "sourceUrl": "https:                   | "sourceUrl": "http:                   | sourceUrl
            "sourcePolicyId": "P1"                 | "sourcePolicyId": "P2"                | 파일 이름은 YOUTH_CENTER-P2.json
            "source": "YOUTH_CENTER"               | "source": "MANUAL"                    | source: 수집한
            "policyName"                           | "policyNam"                           | 모르는 키예요(policyNam)
            "note": "기관 확인 필요"                | "note": ""                            | unstructured[0].note
            "field": "recognizedIncome"            | "field": "sigunguCode"                | unstructured[1].field
            "age": 45                              | "age": "45"                           | examples[1].profile.age
            "expected": "NOT_ELIGIBLE"             | "expected": "LIKELY"                  | examples: 조건에 맞는
            "expected": "NOT_ELIGIBLE"             | "expected": "CLOSED"                  | examples[1].expected
            """, quoteCharacter = '`')
    void 형식에_맞지_않으면_어디가_틀렸는지_알려준다(String from, String to, String problem) {
        String broken = VALID.replaceFirst(java.util.regex.Pattern.quote(from), java.util.regex.Matcher.quoteReplacement(to));
        assertThat(broken).as("바꿀 곳을 찾지 못했다").isNotEqualTo(VALID);

        assertThat(problems(broken)).anySatisfy(found -> assertThat(found).contains(problem));
    }

    @Test
    void JSON이_아니거나_같은_키가_둘이거나_묶음_안에_묶음이_있으면_거부한다() {
        assertThat(problems("{ \"source\": ")).singleElement().asString().startsWith("JSON을 읽을 수 없어요");
        assertThat(problems(VALID.replaceFirst("\"version\": 2", "\"version\": 2, \"version\": 3")))
                .singleElement().asString().startsWith("JSON을 읽을 수 없어요");
        assertThat(problems(VALID.replaceFirst("\\{ \"field\": \"employmentStatus\"",
                "{ \"logic\": \"AND\", \"conditions\": [] }, { \"field\": \"employmentStatus\"")))
                .anySatisfy(problem -> assertThat(problem).contains("묶음 안에 묶음"));
    }

    @Test
    void 지역별_파일에는_여러_정책을_묶고_틀린_정책이_있으면_어느_정책인지_알려준다() {
        String another = VALID.replace("\"P1\"", "\"P2\"");

        assertThat(reader.read("11440.json", bundle(VALID, another))).extracting(RuleFile::sourcePolicyId).containsExactly("P1", "P2");

        assertThat(catchThrowableOfType(RuleFileException.class, () -> reader.read("11440.json",
                bundle(VALID, another.replace("\"version\": 2", "\"version\": 0")))).problems())
                .singleElement().asString().startsWith("YOUTH_CENTER-P2 version");
        assertThat(catchThrowableOfType(RuleFileException.class, () -> reader.read("11440.json", bundle())).problems())
                .singleElement().asString().startsWith("policies");
    }

    @Test
    void 비교할_수_없는_조건은_이름만_적어도_되지만_이름도_메모도_없으면_거부한다() {
        String nameOnly = VALID.replace(", \"note\": \"재산 입력이 없음\"", "");
        assertThat(reader.read(FILE, nameOnly).getFirst().rules()).last().extracting(Rule::name).isEqualTo("재산");

        assertThat(problems(VALID.replace(", \"note\": \"기관 확인 필요\"", "")))
                .singleElement().asString().startsWith("unstructured[0]: name이나 note");
    }

    @Test
    void 파일_이름에_쓰기_어려운_글자는_바꾼다() {
        assertThat(RuleFile.fileName(CollectionSource.KOSAF, "ab12#2")).isEqualTo("KOSAF-ab12_2.json");
    }

    private static String bundle(String... policies) {
        return "{ \"area\": \"서울특별시 마포구\", \"policies\": [" + String.join(",", policies) + "] }";
    }

    private List<String> problems(String json) {
        return catchThrowableOfType(RuleFileException.class, () -> reader.read(FILE, json)).problems();
    }
}
