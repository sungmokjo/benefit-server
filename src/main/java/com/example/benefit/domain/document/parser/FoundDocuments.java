package com.example.benefit.domain.document.parser;

import com.example.benefit.domain.document.entity.DocumentRequirement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** 원문에서 찾은 서류를 모아 두었다가 같은 서류끼리 하나로 합친다. */
final class FoundDocuments {

    /** 표 열 길이(policy_documents) */
    static final int MAX_CONDITION_LENGTH = 500;
    static final int MAX_SOURCE_LENGTH = 1000;

    private static final List<DocumentRequirement> BY_NEED =
            List.of(DocumentRequirement.REQUIRED, DocumentRequirement.CONDITIONAL, DocumentRequirement.OPTIONAL);

    private final List<Found> found = new ArrayList<>();
    private final List<Unmatched> unmatched = new ArrayList<>();
    private String commonValidity;
    private int lastFoundFrom;
    private int lastUnmatchedFrom;

    /** 다음에 더하는 서류들이 마지막 줄의 서류가 된다. */
    void startLine() {
        lastFoundFrom = found.size();
        lastUnmatchedFrom = unmatched.size();
    }

    Found add(String name, Scope scope, String source) {
        Found item = new Found(name, scope, source);
        found.add(item);
        return item;
    }

    void remove(Found item) {
        found.remove(item);
    }

    /** 마스터에 없는 서류. 여럿 중 하나면 그렇게 적은 원문으로 둔다. */
    void addUnmatched(String text, Scope scope) {
        String name = DocumentPhrases.withoutTrailingWords(text);
        List<String> conditions = new ArrayList<>(scope.conditions());
        if (scope.choice() != null && scope.choice().contains(name)) {
            name = scope.choice();
        } else if (scope.choice() != null) {
            conditions.add(scope.choice()); // 머리말 "아래 서류 중 택1"
        }
        for (String condition : conditions) { // 조건은 앞에 따로 적는다
            String separator = DocumentPhrases.hasCondition(condition) ? "^\\s*[:：,\\s]\\s*" : "^\\s*[:：]\\s*"; // "사망" 다음의 "사망 진단서"는 서류 이름이다
            if (name.startsWith(condition)) {
                String rest = name.substring(condition.length());
                name = rest.replaceFirst(separator, "").equals(rest) ? name : rest.replaceFirst(separator, "");
            }
        }
        unmatched.add(new Unmatched(name, scope.official(), String.join(", ", conditions)));
    }

    int size() {
        return found.size();
    }

    boolean isEmpty() {
        return merge().isEmpty();
    }

    /** 마스터에 없는 서류들의 이름. */
    List<String> unmatchedNames() {
        return unmatched.stream().map(Unmatched::text).toList();
    }

    /** 다른 글에서 찾은 서류를 뒤에 잇는다. 한쪽의 조건은 다른 쪽에 걸리지 않지만, "모든 서류는 1개월 이내 발급분"은 양쪽에 다 걸린다. */
    FoundDocuments with(FoundDocuments others) {
        FoundDocuments all = new FoundDocuments();
        all.found.addAll(found);
        all.found.addAll(others.found);
        all.unmatched.addAll(unmatched);
        all.unmatched.addAll(others.unmatched);
        all.commonValidity = others.commonValidity != null ? others.commonValidity : commonValidity;
        return all;
    }

    /** from번째부터 더한 서류. */
    List<Found> since(int from) {
        return List.copyOf(found.subList(from, found.size()));
    }

    /** 마지막 줄의 서류. */
    List<Found> last() {
        return found.subList(lastFoundFrom, found.size());
    }

    void addConditionToLast(String condition) {
        last().forEach(item -> item.addCondition(condition));
        unmatched.subList(lastUnmatchedFrom, unmatched.size())
                .replaceAll(item -> new Unmatched(item.text(), item.official(), item.condition().isEmpty() ? condition : item.condition() + ", " + condition));
    }

    /** 모든 서류에 걸리는 유효기간. 예: "모든 서류는 1개월 이내 발급분" */
    void setCommonValidity(String validity) {
        commonValidity = validity;
    }

    /** 처음 나온 순서대로. '그 밖의 서류'는 맨 뒤. */
    List<ParsedDocument> merge() {
        Map<String, List<Found>> byName = found.stream().collect(Collectors.groupingBy(item -> item.name, LinkedHashMap::new, Collectors.toList()));
        List<ParsedDocument> documents = new ArrayList<>();
        byName.forEach((name, items) -> documents.add(merge(name, items)));
        others().ifPresent(documents::add);
        return documents;
    }

    /** 한 번이라도 필수로 적혀 있으면 필수, 그다음 조건부, 선택. */
    private ParsedDocument merge(String name, List<Found> items) {
        // '※' 설명에만 나온 서류는 내라는 것인지 확실하지 않다
        boolean noteOnly = items.stream().allMatch(item -> item.note);
        List<Found> counted = noteOnly ? items : items.stream().filter(item -> !item.note).toList();
        DocumentRequirement requirement = BY_NEED.stream().filter(need -> counted.stream().anyMatch(item -> item.requirement() == need)).findFirst().orElseThrow();
        List<Found> deciding = counted.stream().filter(item -> item.requirement() == requirement).toList();
        String condition = join(deciding.stream().map(Found::conditionText).toList(), " / ", MAX_CONDITION_LENGTH);
        String validity = items.stream().map(item -> item.validity).filter(Objects::nonNull).findFirst()
                .orElse(DocumentNames.isCertificate(name) ? commonValidity : null);
        return new ParsedDocument(name, requirement, condition, items.stream().anyMatch(item -> item.official),
                noteOnly || deciding.stream().anyMatch(item -> item.agencyCheck || item.isEither()), validity,
                join(items.stream().map(item -> item.source).toList(), "\n", MAX_SOURCE_LENGTH));
    }

    /** 마스터에 없는 서류를 원문 그대로 모은 '그 밖의 서류'. 공무원이 확인하는 것은 따로 적는다. */
    private Optional<ParsedDocument> others() {
        String submitted = textOf(unmatched.stream().filter(item -> !item.official()).toList());
        String official = textOf(unmatched.stream().filter(Unmatched::official).toList());
        if (submitted == null && official == null) {
            return Optional.empty();
        }
        List<String> texts = new ArrayList<>();
        if (submitted != null) {
            texts.add(submitted);
        }
        if (official != null) {
            texts.add(submitted == null ? official : DocumentSections.title(DocumentSections.OFFICIAL_CHECK) + " " + official);
        }
        String text = join(texts, " / ", MAX_CONDITION_LENGTH);
        return Optional.of(new ParsedDocument(DocumentNames.OTHER, DocumentRequirement.CONDITIONAL, text, submitted == null, true, null, text));
    }

    /** 조건이 같은 서류끼리 묶는다. 예: "신청서, 서약서 / 대리인 신청 시: 위임장" */
    private static String textOf(List<Unmatched> items) {
        Map<String, List<String>> byCondition = items.stream().collect(Collectors.groupingBy(Unmatched::condition, LinkedHashMap::new,
                Collectors.mapping(Unmatched::text, Collectors.toList())));
        List<String> groups = new ArrayList<>();
        byCondition.forEach((condition, names) -> groups.add((condition.isEmpty() ? "" : condition + ": ") + join(names, ", ", MAX_CONDITION_LENGTH)));
        return join(groups, " / ", MAX_CONDITION_LENGTH);
    }

    /** 띄어쓰기만 다른 말은 한 번만, max자를 넘지 않게 잇는다. 이을 말이 없으면 null. */
    private static String join(Collection<String> texts, String separator, int max) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> parts = texts.stream().filter(text -> text != null && !text.isBlank() && seen.add(text.replaceAll("\\s+", ""))).toList();
        String joined = String.join(separator, parts);
        return joined.isEmpty() ? null : DocumentPhrases.cut(joined, max);
    }

    private record Unmatched(String text, boolean official, String condition) {
    }

    /** 원문에서 찾은 서류 하나. 같은 서류를 여러 번 찾을 수 있다. */
    static final class Found {
        private final String name;
        private final String source;
        private final boolean note;
        private final Set<String> conditions = new LinkedHashSet<>();
        private boolean official;
        private boolean optional;
        private boolean agencyCheck;
        private String either;
        private String validity;

        private Found(String name, Scope scope, String source) {
            this.name = name;
            this.source = source;
            this.note = scope.note();
            this.conditions.addAll(scope.conditions());
            this.official = scope.official();
            this.optional = scope.optional();
            this.either = scope.choice();
            this.validity = DocumentNames.isCertificate(name) ? scope.validity() : null;
        }

        boolean isNamed(String other) {
            return name.equals(other);
        }

        void addCondition(String condition) {
            conditions.add(condition);
        }

        /** 행정정보 공동이용으로 볼 수 있는 것은 증명서뿐이다. 통장·신분증·계약서는 신청인이 낸다. */
        void checkedByOfficial() {
            official |= DocumentNames.isCertificate(name);
        }

        void makeOptional() {
            optional = true;
        }

        void askAgency() {
            agencyCheck = true;
        }

        /** 이 서류를 내야 하는지 원문만으로는 알 수 없다. text는 그렇게 적은 원문. */
        void oneOf(String text) {
            if (either == null) {
                either = text;
            }
        }

        void validFor(String text) {
            validity = text;
        }

        boolean hasValidity() {
            return validity != null;
        }

        /** 공무원이 확인하는 서류는 '등·초본'처럼 모호해도 신청인이 고를 일이 없다. */
        private boolean isEither() {
            return either != null && !official;
        }

        private DocumentRequirement requirement() {
            if (optional) {
                return DocumentRequirement.OPTIONAL;
            }
            return isEither() || !conditions.isEmpty() ? DocumentRequirement.CONDITIONAL : DocumentRequirement.REQUIRED;
        }

        private String conditionText() {
            List<String> texts = new ArrayList<>(conditions);
            if (isEither()) {
                texts.removeIf(either::contains);
                texts.add(either);
            }
            return String.join(", ", texts);
        }
    }
}
