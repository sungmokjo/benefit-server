package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.collection.entity.CollectionSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * 수집한 정책의 구조화된 값(정부24 지원조건 JA 코드, 온통청년 나이)으로 규칙 파일 초안을 만든다(ADM-01).
 * 발췌(excerpt)와 기대 판정표(examples)를 비워 두므로 초안 그대로는 규칙 파일 검사를 통과하지 못한다.
 * 사람이 원문과 대조해 채워야 한다.
 *
 * @param json  규칙 파일 모양의 초안
 * @param notes 원문에서 확인할 것
 */
record RuleDraft(Map<String, Object> json, List<String> notes) {

    private static final Map<String, String> NAMES = new TreeMap<>(Map.ofEntries(
            Map.entry("JA0301", "예비부부·난임"), Map.entry("JA0302", "임산부"), Map.entry("JA0303", "출산·입양"),
            Map.entry("JA0313", "농업인"), Map.entry("JA0314", "어업인"), Map.entry("JA0315", "축산업인"),
            Map.entry("JA0316", "임업인"), Map.entry("JA0317", "초등학생"), Map.entry("JA0318", "중학생"),
            Map.entry("JA0319", "고등학생"), Map.entry("JA0320", "대학생·대학원생"), Map.entry("JA0326", "근로자·직장인"),
            Map.entry("JA0327", "구직자·실업자"), Map.entry("JA0328", "장애인"), Map.entry("JA0329", "국가보훈대상자"),
            Map.entry("JA0330", "질병·질환자"), Map.entry("JA0401", "다문화가족"), Map.entry("JA0402", "북한이탈주민"),
            Map.entry("JA0403", "한부모·조손가정"), Map.entry("JA0404", "1인 가구"), Map.entry("JA0411", "다자녀가구"),
            Map.entry("JA0412", "무주택세대"), Map.entry("JA0413", "신규전입"), Map.entry("JA0414", "확대가족")));
    /** 회원 정보와 비교할 수 있는 코드 → 항목, 연산자, 값 */
    private static final Map<String, List<Object>> COMPARABLE = Map.of(
            "JA0320", List.of("enrollmentStatus", "IN", List.of("ENROLLED", "ON_LEAVE")),
            "JA0326", List.of("employmentStatus", "EQ", "EMPLOYED"),
            "JA0327", List.of("employmentStatus", "EQ", "SEEKING"),
            "JA0328", List.of("disability", "EQ", true),
            "JA0329", List.of("veteran", "EQ", true),
            "JA0401", List.of("multicultural", "EQ", true),
            "JA0402", List.of("northKoreanDefector", "EQ", true),
            "JA0404", List.of("householdSize", "EQ", 1),
            "JA0412", List.of("homeless", "EQ", true));
    private static final Map<String, String> CHECKS = Map.of(
            "JA0320", "대학생: 고등학교 재학생도 통과한다. 학교 종류(schoolType)를 넣을지, 휴학생·졸업예정자가 되는지 확인",
            "JA0326", "근로자: 자영업(SELF_EMPLOYED)도 되는지 확인",
            "JA0327", "구직자: 구직 활동을 하지 않는 미취업자(NOT_SEEKING)도 되는지 확인");
    /** 정부24가 '제한 없음' 대신 쓰는 최대 나이(99, 120, 999 등) */
    private static final int NO_MAX_AGE = 99;
    /** 그 묶음에 조건이 없다는 코드 */
    private static final Set<String> NO_CONDITION = Set.of("JA0322", "JA0410");
    /** 중위소득 구간 코드와 그 구간의 끝(%) */
    private static final Map<String, Integer> INCOME = new TreeMap<>(Map.of(
            "JA0201", 50, "JA0202", 75, "JA0203", 100, "JA0204", 200, "JA0205", Integer.MAX_VALUE));

    /**
     * @param text       수집한 원문(대상·선정 기준·지원 내용)
     * @param conditions 정부24 지원조건(코드 → 'Y'나 나이). 없으면 빈 맵
     */
    record Source(CollectionSource source, String sourcePolicyId, String name, String sourceUrl, String text,
                  Map<String, String> conditions, YouthAge youthAge) {
    }

    /**
     * 온통청년 원본의 나이. 온통청년 화면은 연령제한여부(sprtTrgtAgeLmtYn)가 Y면 '제한없음', 아니면 최소~최대 나이로 보여준다.
     *
     * @param min 최소 나이. 없으면 0
     * @param max 최대 나이. 없으면 0
     */
    record YouthAge(boolean noLimit, int min, int max) {

        static final YouthAge NONE = new YouthAge(true, 0, 0);
    }

    static RuleDraft of(Source policy) {
        List<Object> conditions = new ArrayList<>();
        List<Object> unstructured = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        Map<String, String> codes = new TreeMap<>(policy.conditions());
        age(policy, conditions, notes);
        if (codes.containsKey("JA0101") != codes.containsKey("JA0102")) {
            conditions.add(condition("gender", "EQ", codes.containsKey("JA0101") ? "MALE" : "FEMALE"));
        }
        income(codes.keySet(), conditions, unstructured, notes);
        family("JA03", codes.keySet(), conditions, unstructured, notes);
        family("JA04", codes.keySet(), conditions, unstructured, notes);
        if (codes.keySet().stream().anyMatch(code -> code.startsWith("JA1") || code.startsWith("JA2"))) {
            notes.add("사업자·기업 조건 코드가 있다. 개인이 신청하는 정책인지 확인");
        }
        notes.add("코드에 없는 조건(거주 기간, 재산, 중복 수혜 제한 등)을 원문에서 찾아 unstructured에 넣기");
        notes.add("excerpt는 아래 원문에서 그대로 옮기고, examples에 맞는 회원과 맞지 않는 회원을 넣기");

        Map<String, Object> json = new LinkedHashMap<>();
        json.put("source", policy.source().name());
        json.put("sourcePolicyId", policy.sourcePolicyId());
        json.put("policyName", policy.name());
        json.put("version", 1);
        json.put("sourceUrl", policy.sourceUrl() == null ? "" : policy.sourceUrl());
        json.put("rules", group("AND", conditions));
        json.put("unstructured", unstructured);
        json.put("examples", List.of());
        return new RuleDraft(json, notes);
    }

    /** 온통청년 나이를 먼저 쓴다. 정부24 나이 코드는 원문에 없는 값이 많아, 원문에 그 나이가 있을 때만 쓴다. */
    private static void age(Source policy, List<Object> conditions, List<String> notes) {
        YouthAge youth = policy.youthAge();
        if (youth.min() > 0 || youth.max() > 0) {
            if (youth.noLimit()) {
                notes.add("나이: 온통청년은 '제한 없음'인데 나이 값(" + range(youth.min(), youth.max()) + ")이 있다. 원문에서 확인");
            } else {
                age(youth.min(), youth.max(), conditions);
                return;
            }
        }
        int min = number(policy.conditions().get("JA0110"));
        int max = number(policy.conditions().get("JA0111"));
        if (min == 0 && (max == 0 || max >= NO_MAX_AGE)) {
            return;
        }
        if ((min == 0 || mentions(policy.text(), min)) && (max == 0 || max >= NO_MAX_AGE || mentions(policy.text(), max))) {
            age(min, max, conditions);
        } else {
            notes.add("나이: 지원조건 코드는 " + range(min, max) + "인데 원문에 그 나이가 없어 조건에 넣지 않았다");
        }
    }

    private static void age(int min, int max, List<Object> conditions) {
        boolean limited = max > 0 && max < NO_MAX_AGE;
        if (min > 0 && limited) {
            conditions.add(condition("age", "BETWEEN", List.of(min, max)));
        } else if (min > 0) {
            conditions.add(condition("age", "GTE", min));
        } else if (limited) {
            conditions.add(condition("age", "LTE", max));
        }
    }

    private static String range(int min, int max) {
        return (min == 0 ? "" : min) + "~" + (max == 0 || max >= NO_MAX_AGE ? "" : max) + "세";
    }

    /** 원문에 '19세', '19~34세'처럼 나이로 적혀 있는지. 전화번호나 금액 속 숫자는 나이로 보지 않는다. */
    private static boolean mentions(String text, int age) {
        return Pattern.compile("(?<!\\d)" + age + "\\s*(세|[~∼～-]\\s*(만\\s*)?\\d{2}\\s*세)").matcher(text).find();
    }

    /** 가장 낮은 구간부터 이어질 때만 'N% 이하'로 바꿀 수 있다. */
    private static void income(Set<String> codes, List<Object> conditions, List<Object> unstructured, List<String> notes) {
        List<String> brackets = INCOME.keySet().stream().toList();
        List<String> mine = brackets.stream().filter(codes::contains).toList();
        if (mine.isEmpty() || mine.size() == brackets.size()) {
            return;
        }
        if (!mine.equals(brackets.subList(0, mine.size()))) {
            unstructured.add(unstructured("소득", "중위소득 구간 코드 " + mine + "가 낮은 구간부터 이어지지 않는다"));
            return;
        }
        Map<String, Object> condition = condition("householdMonthlyIncome", "LTE", INCOME.get(mine.getLast()));
        condition.put("unit", ConditionEvaluator.MEDIAN_PERCENT);
        conditions.add(condition);
        notes.add("소득: 코드는 구간이 넓다. 원문의 비율(예: 60%, 150%)로 고치고, 소득인정액 기준이면 recognizedIncome으로 바꾸기");
    }

    /** 같은 묶음의 코드가 여럿이면 하나만 맞아도 되는 것으로 본다. 비교할 수 없는 코드가 섞이면 전체를 비교하지 않는다. */
    private static void family(String prefix, Set<String> codes, List<Object> conditions, List<Object> unstructured,
                               List<String> notes) {
        List<String> mine = codes.stream().filter(code -> code.startsWith(prefix)).toList();
        if (mine.isEmpty() || mine.stream().anyMatch(NO_CONDITION::contains)) {
            return;
        }
        String names = mine.stream().map(code -> NAMES.getOrDefault(code, code)).reduce((a, b) -> a + ", " + b).orElse("");
        if (!COMPARABLE.keySet().containsAll(mine)) {
            unstructured.add(unstructured(prefix.equals("JA03") ? "대상 특성" : "가구 특성", "지원조건 코드: " + names));
            return;
        }
        mine.stream().filter(CHECKS::containsKey).map(CHECKS::get).forEach(notes::add);
        List<Object> members = mine.stream().map(COMPARABLE::get)
                .map(rule -> (Object) condition((String) rule.get(0), (String) rule.get(1), rule.get(2))).toList();
        if (members.size() == 1) {
            conditions.add(members.getFirst());
        } else {
            conditions.add(group("OR", members));
            notes.add(names + ": 하나만 맞아도 되는지, 모두 맞아야 하는지 확인");
        }
    }

    private static Map<String, Object> condition(String field, String operator, Object value) {
        Map<String, Object> condition = new LinkedHashMap<>();
        condition.put("field", field);
        condition.put("operator", operator);
        condition.put("value", value);
        condition.put("core", true);
        condition.put("excerpt", "");
        return condition;
    }

    private static Map<String, Object> unstructured(String name, String note) {
        Map<String, Object> condition = new LinkedHashMap<>();
        condition.put("name", name);
        if (name.equals("소득")) {
            condition.put("field", ConditionEvaluator.MONTHLY_INCOME);
        }
        condition.put("excerpt", "");
        condition.put("note", note);
        return condition;
    }

    private static Map<String, Object> group(String logic, List<Object> conditions) {
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("logic", logic);
        group.put("conditions", conditions);
        return group;
    }

    private static int number(String value) {
        return value != null && value.matches("\\d{1,3}") ? Integer.parseInt(value) : 0;
    }
}
