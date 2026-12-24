package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.web.HttpsUrl;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleOperator;
import com.example.benefit.domain.eligibility.service.RuleFile.Example;
import com.example.benefit.domain.eligibility.service.RuleFile.Rule;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 규칙 파일(resources/rules)을 읽고 검사한다(ADM-01). 형식은 docs/eligibility-rules.md에 있다.
 * 파일 하나에 정책 하나를 적거나, 지역별로 여러 정책을 묶어 적는다(area, policies).
 * 잘못 적은 키 이름도 그냥 넘어가지 않는다: 조건 하나가 조용히 빠지면 틀린 판정이 나가기 때문이다.
 */
@Component
class RuleFileReader {

    private static final Set<String> FILE_KEYS =
            Set.of("source", "sourcePolicyId", "policyName", "version", "sourceUrl", "rules", "unstructured", "examples");
    private static final Set<String> BUNDLE_KEYS = Set.of("area", "policies");
    private static final Set<String> GROUP_KEYS = Set.of("logic", "conditions");
    private static final Set<String> CONDITION_KEYS =
            Set.of("name", "field", "operator", "value", "unit", "refYear", "core", "excerpt");
    private static final Set<String> UNSTRUCTURED_KEYS = Set.of("name", "field", "excerpt", "note");
    private static final Set<String> EXAMPLE_KEYS = Set.of("profile", "expected");
    /** 조건 묶음만으로 정해지는 결과. 신청 기간·중복 수혜에 달린 결과는 기대 판정표에 쓰지 않는다. */
    private static final Set<MatchStatus> EXPECTED =
            Set.of(MatchStatus.LIKELY, MatchStatus.NEEDS_INFO, MatchStatus.PARTIAL, MatchStatus.NOT_ELIGIBLE);
    private static final String UNSTRUCTURED_NAME = "그 밖의 조건";
    private static final int MAX_NAME = 100;
    private static final int MAX_EXCERPT = 1000;
    private static final int MAX_VALUE = 500;
    private static final int MAX_URL = 1000;

    private final JsonMapper jsonMapper;

    RuleFileReader(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper.rebuild()
                .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .build();
    }

    /**
     * 파일에 든 정책들의 규칙. 정책 하나짜리 파일이면 하나다.
     *
     * @throws RuleFileException JSON이 아니거나 형식에 맞지 않을 때. 한 정책만 틀려도 파일 전체를 거부한다
     */
    List<RuleFile> read(String fileName, String json) {
        JsonNode root;
        try {
            root = jsonMapper.readTree(json);
        } catch (JacksonException e) {
            throw new RuleFileException(fileName, List.of("JSON을 읽을 수 없어요: " + e.getOriginalMessage()));
        }
        Checker checker = new Checker();
        List<RuleFile> files = root.has("policies") ? checker.bundle(root) : Collections.singletonList(checker.single(fileName, root));
        if (!checker.problems.isEmpty()) {
            throw new RuleFileException(fileName, checker.problems);
        }
        return files;
    }

    /** 파일 하나를 읽으면서 문제를 모은다. 문제가 있어도 끝까지 읽어 한 번에 알려준다. */
    private static final class Checker {

        final List<String> problems = new ArrayList<>();

        /** 여러 정책을 묶은 파일. 문제에는 어느 정책인지 붙인다. area는 파일을 여는 사람이 보는 지역 이름이다. */
        List<RuleFile> bundle(JsonNode root) {
            object(root, "파일", BUNDLE_KEYS);
            text(root, "", "area", MAX_NAME);
            List<RuleFile> files = new ArrayList<>();
            for (JsonNode policy : array(root.path("policies"), "policies", 1)) {
                Checker checker = new Checker();
                files.add(checker.file(policy));
                String name = policy.path("source").asString("") + "-" + policy.path("sourcePolicyId").asString("");
                checker.problems.forEach(problem -> problems.add(name + " " + problem));
            }
            return files;
        }

        RuleFile single(String fileName, JsonNode root) {
            RuleFile file = file(root);
            if (file != null && file.source() != null && file.sourcePolicyId() != null) {
                String expected = RuleFile.fileName(file.source(), file.sourcePolicyId());
                if (!expected.equals(fileName)) {
                    problems.add("파일 이름은 " + expected + "이어야 해요");
                }
            }
            return file;
        }

        private RuleFile file(JsonNode root) {
            if (!object(root, "정책", FILE_KEYS)) {
                return null;
            }
            CollectionSource source = constant(root, "", "source", CollectionSource.class).orElse(null);
            if (source == CollectionSource.MANUAL) {
                problems.add("source: 수집한 정책의 원천만 쓸 수 있어요");
            }
            String sourcePolicyId = text(root, "", "sourcePolicyId", MAX_NAME);
            String policyName = text(root, "", "policyName", 300);
            JsonNode version = root.path("version");
            if (!version.isInt() || version.intValue() < 1) {
                problems.add("version: 1 이상 정수여야 해요");
            }
            String sourceUrl = text(root, "", "sourceUrl", MAX_URL);
            if (sourceUrl != null && !HttpsUrl.isValid(sourceUrl)) {
                problems.add("sourceUrl: https로 시작하는 주소여야 해요");
            }
            List<Rule> rules = new ArrayList<>();
            conditions(root.path("rules"), rules);
            unstructured(root.path("unstructured"), rules);
            List<Example> examples = examples(root.path("examples"));
            return new RuleFile(source, sourcePolicyId, policyName, version.asInt(0), sourceUrl, List.copyOf(rules), examples);
        }

        /** 맨 위 묶음은 AND이고, 그 안에는 조건이나 OR 묶음(조건만 든 것)을 둔다. 판정 엔진이 그룹끼리는 AND로만 보기 때문이다. */
        private void conditions(JsonNode group, List<Rule> rules) {
            if (!object(group, "rules", GROUP_KEYS)) {
                return;
            }
            if (logic(group, "rules") == GroupLogic.OR) {
                problems.add("rules.logic: 맨 위는 AND여야 해요. '또는'은 conditions 안에 묶음으로 넣어 주세요");
            }
            List<JsonNode> conditions = array(group.path("conditions"), "rules.conditions", 1);
            for (int i = 0; i < conditions.size(); i++) {
                JsonNode node = conditions.get(i);
                String at = "rules.conditions[" + i + "]";
                int groupNo = i + 1;
                if (node.has("logic") || node.has("conditions")) {
                    orGroup(node, at, groupNo, rules);
                } else {
                    condition(node, at, groupNo, GroupLogic.AND, 0).ifPresent(rules::add);
                }
            }
        }

        private void orGroup(JsonNode group, String at, int groupNo, List<Rule> rules) {
            if (!object(group, at, GROUP_KEYS)) {
                return;
            }
            if (logic(group, at) == GroupLogic.AND) {
                problems.add(at + ".logic: 안쪽 묶음은 OR만 쓸 수 있어요. AND 조건은 밖으로 꺼내 주세요");
            }
            List<JsonNode> conditions = array(group.path("conditions"), at + ".conditions", 2);
            List<Rule> members = new ArrayList<>();
            for (int i = 0; i < conditions.size(); i++) {
                String inner = at + ".conditions[" + i + "]";
                if (conditions.get(i).has("logic") || conditions.get(i).has("conditions")) {
                    problems.add(inner + ": 묶음 안에 묶음을 넣을 수 없어요");
                } else {
                    condition(conditions.get(i), inner, groupNo, GroupLogic.OR, i).ifPresent(members::add);
                }
            }
            if (members.stream().map(Rule::type).distinct().count() > 1) {
                problems.add(at + ": 한 묶음의 core는 모두 같아야 해요");
            }
            rules.addAll(members);
        }

        private Optional<Rule> condition(JsonNode node, String at, int groupNo, GroupLogic logic, int sortOrder) {
            if (!object(node, at, CONDITION_KEYS)) {
                return Optional.empty();
            }
            String excerpt = excerpt(node, at);
            JsonNode core = node.path("core");
            if (!core.isBoolean()) {
                problems.add(at + ".core: true나 false여야 해요");
            }
            String key = text(node, at, "field", MAX_NAME);
            Optional<RuleField> field = key == null ? Optional.empty() : RuleField.of(key);
            if (key != null && field.isEmpty()) {
                problems.add(at + ".field: 쓸 수 없는 항목이에요(" + key + "). 비교할 수 없는 조건은 unstructured에 넣어 주세요");
            }
            Optional<RuleOperator> operator = constant(node, at, "operator", RuleOperator.class);
            if (field.isEmpty() || operator.isEmpty()) {
                return Optional.empty();
            }
            if (!field.get().kind.operators.contains(operator.get())) {
                problems.add(at + ".operator: " + key + "에는 "
                        + field.get().kind.operators.stream().map(Enum::name).sorted().collect(Collectors.joining(", "))
                        + "만 쓸 수 있어요");
                return Optional.empty();
            }
            String name = node.has("name") ? text(node, at, "name", MAX_NAME) : field.get().label;
            return Optional.of(new Rule(groupNo, logic, sortOrder, name,
                    core.asBoolean(true) ? ConditionType.CORE : ConditionType.EXTRA, key, operator.get(),
                    value(node.path("value"), at + ".value", field.get(), operator.get()), unit(node, at, field.get()), excerpt));
        }

        /** 값을 DB에 넣는 모양(쉼표로 이은 글자)으로 바꾼다. IN과 BETWEEN은 배열, 나머지는 값 하나다. */
        private String value(JsonNode node, String at, RuleField field, RuleOperator operator) {
            boolean many = operator == RuleOperator.IN || operator == RuleOperator.BETWEEN;
            if (many != node.isArray()) {
                problems.add(at + ": " + operator + "의 값은 " + (many ? "배열이어야 해요" : "하나여야 해요"));
                return null;
            }
            List<JsonNode> nodes = many ? List.copyOf(node.values()) : List.of(node);
            List<Object> values = new ArrayList<>();
            for (JsonNode each : nodes) {
                Object value = each.isInt() ? (Object) each.intValue() : each.isBoolean() ? (Object) each.booleanValue()
                        : each.isString() ? each.stringValue() : null;
                if (value == null || !field.accepts(value)) {
                    problems.add(at + ": " + field.key + "에 쓸 수 없는 값이에요(" + each + "). 쓸 수 있는 값: " + field.allowed());
                    return null;
                }
                values.add(value);
            }
            if (values.isEmpty() || values.stream().distinct().count() != values.size()) {
                problems.add(at + ": 값이 비었거나 겹쳐요");
            } else if (operator == RuleOperator.BETWEEN && (values.size() != 2 || !field.ordered(values.get(0), values.get(1)))) {
                problems.add(at + ": BETWEEN은 [작은 값, 큰 값] 두 개여야 해요");
            }
            String joined = values.stream().map(Object::toString).collect(Collectors.joining(","));
            if (joined.length() > MAX_VALUE) {
                problems.add(at + ": 값이 너무 많아요");
            }
            return joined;
        }

        /** 소득 비율 조건만 단위를 쓴다. refYear를 적으면 그 해 기준중위소득, 없으면 적용 중인 기준으로 본다. */
        private String unit(JsonNode node, String at, RuleField field) {
            if (field.kind != RuleField.Kind.MEDIAN_PERCENT) {
                if (node.has("unit") || node.has("refYear")) {
                    problems.add(at + ": unit과 refYear는 소득 조건에만 써요");
                }
                return null;
            }
            if (!node.path("unit").isString() || !ConditionEvaluator.MEDIAN_PERCENT.equals(node.path("unit").stringValue())) {
                problems.add(at + ".unit: 소득 조건에는 " + ConditionEvaluator.MEDIAN_PERCENT + "를 적어 주세요");
            }
            if (!node.has("refYear")) {
                return ConditionEvaluator.MEDIAN_PERCENT;
            }
            JsonNode year = node.path("refYear");
            if (!year.isInt() || year.intValue() < 2015 || year.intValue() > 2100) {
                problems.add(at + ".refYear: 연도(예: 2027)여야 해요");
            }
            return ConditionEvaluator.MEDIAN_PERCENT + "_" + year.asInt(0);
        }

        /**
         * 비교할 수 없는 조건. 원문만 보여주고 확인 필요(U3)로 판정한다. note는 검수하는 사람이 보는 메모라 저장하지 않는다.
         * 소득에 대한 조건이면 field에 소득 항목을 적는다. 적지 않으면 비교표가 '소득 기준 없음'으로 보인다.
         */
        private void unstructured(JsonNode list, List<Rule> rules) {
            if (list.isMissingNode()) {
                return;
            }
            List<JsonNode> nodes = array(list, "unstructured", 0);
            int lastGroup = rules.stream().mapToInt(Rule::groupNo).max().orElse(0);
            for (int i = 0; i < nodes.size(); i++) {
                String at = "unstructured[" + i + "]";
                if (!object(nodes.get(i), at, UNSTRUCTURED_KEYS)) {
                    continue;
                }
                if (!nodes.get(i).has("name") && !nodes.get(i).has("note")) {
                    problems.add(at + ": name이나 note에 무엇을 확인해야 하는지 적어 주세요");
                }
                if (nodes.get(i).has("note")) {
                    text(nodes.get(i), at, "note", MAX_EXCERPT);
                }
                String name = nodes.get(i).has("name") ? text(nodes.get(i), at, "name", MAX_NAME) : UNSTRUCTURED_NAME;
                String field = EligibilityRule.NO_FIELD;
                if (nodes.get(i).has("field")) {
                    field = text(nodes.get(i), at, "field", MAX_NAME);
                    if (field != null && !ConditionEvaluator.INCOME_FIELDS.contains(field)) {
                        problems.add(at + ".field: 소득 항목("
                                + ConditionEvaluator.INCOME_FIELDS.stream().sorted().collect(Collectors.joining(", "))
                                + ")만 적을 수 있어요");
                    }
                }
                rules.add(new Rule(lastGroup + 1 + i, GroupLogic.AND, 0, name, ConditionType.EXTRA, field,
                        RuleOperator.UNSTRUCTURED, null, null, excerpt(nodes.get(i), at)));
            }
        }

        /** 기대 판정표. 걸리는 회원과 안 걸리는 회원이 하나씩은 있어야 조건을 거꾸로 적은 것을 찾을 수 있다. */
        private List<Example> examples(JsonNode list) {
            List<Example> examples = new ArrayList<>();
            List<JsonNode> nodes = array(list, "examples", 2);
            for (int i = 0; i < nodes.size(); i++) {
                String at = "examples[" + i + "]";
                if (!object(nodes.get(i), at, EXAMPLE_KEYS)) {
                    continue;
                }
                Map<String, Object> profile = profile(nodes.get(i).path("profile"), at + ".profile");
                constant(nodes.get(i), at, "expected", MatchStatus.class).ifPresent(expected -> {
                    if (!EXPECTED.contains(expected)) {
                        problems.add(at + ".expected: " + EXPECTED.stream().map(Enum::name).sorted()
                                .collect(Collectors.joining(", ")) + " 중 하나여야 해요");
                    }
                    examples.add(new Example(profile, expected));
                });
            }
            Set<MatchStatus> expected = examples.stream().map(Example::expected).collect(Collectors.toSet());
            boolean failing = expected.contains(MatchStatus.NOT_ELIGIBLE) || expected.contains(MatchStatus.PARTIAL);
            boolean passing = expected.contains(MatchStatus.LIKELY) || expected.contains(MatchStatus.NEEDS_INFO);
            if (!nodes.isEmpty() && !(failing && passing)) {
                problems.add("examples: 조건에 맞는 회원과 맞지 않는 회원을 하나씩은 넣어 주세요");
            }
            return List.copyOf(examples);
        }

        private Map<String, Object> profile(JsonNode node, String at) {
            Map<String, Object> profile = new LinkedHashMap<>();
            if (!node.isObject()) {
                problems.add(at + ": 회원 정보 묶음이어야 해요");
                return profile;
            }
            node.properties().forEach(entry -> {
                Optional<RuleField> field = RuleField.of(entry.getKey());
                JsonNode value = entry.getValue();
                Object plain = value.isInt() ? (Object) value.intValue() : value.isBoolean() ? (Object) value.booleanValue()
                        : value.isString() ? value.stringValue() : null;
                boolean amount = field.isPresent() && field.get().kind == RuleField.Kind.MEDIAN_PERCENT;
                if (field.isEmpty() || plain == null || (amount ? !(plain instanceof Integer) : !field.get().accepts(plain))) {
                    problems.add(at + "." + entry.getKey() + ": 쓸 수 없는 항목이나 값이에요(" + value + ")");
                } else {
                    profile.put(entry.getKey(), plain);
                }
            });
            return profile;
        }

        private String excerpt(JsonNode node, String at) {
            return text(node, at, "excerpt", MAX_EXCERPT);
        }

        private GroupLogic logic(JsonNode group, String at) {
            return constant(group, at, "logic", GroupLogic.class).orElse(null);
        }

        private boolean object(JsonNode node, String at, Set<String> keys) {
            if (!node.isObject()) {
                problems.add(at + ": { } 묶음이어야 해요");
                return false;
            }
            node.propertyNames().stream().filter(key -> !keys.contains(key))
                    .forEach(key -> problems.add(at + ": 모르는 키예요(" + key + ")"));
            return true;
        }

        private List<JsonNode> array(JsonNode node, String at, int min) {
            if (!node.isArray() || node.size() < min) {
                problems.add(at + ": " + (min == 0 ? "배열이어야 해요" : min + "개 이상 든 배열이어야 해요"));
                return List.of();
            }
            return List.copyOf(node.values());
        }

        private String text(JsonNode node, String at, String key, int max) {
            JsonNode value = node.path(key);
            String text = value.isString() ? value.stringValue().strip() : "";
            if (text.isEmpty() || text.length() > max) {
                problems.add((at.isEmpty() ? "" : at + ".") + key + ": " + max + "자 이하로 적어 주세요(비워 둘 수 없어요)");
                return null;
            }
            return text;
        }

        private <E extends Enum<E>> Optional<E> constant(JsonNode node, String at, String key, Class<E> type) {
            JsonNode value = node.path(key);
            Optional<E> found = Arrays.stream(type.getEnumConstants())
                    .filter(constant -> value.isString() && constant.name().equals(value.stringValue()))
                    .findFirst();
            if (found.isEmpty()) {
                problems.add((at.isEmpty() ? "" : at + ".") + key + ": 쓸 수 없는 값이에요(" + value + ")");
            }
            return found;
        }
    }
}
