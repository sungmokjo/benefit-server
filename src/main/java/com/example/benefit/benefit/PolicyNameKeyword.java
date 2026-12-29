package com.example.benefit.benefit;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 정책 이름으로 찾는 말(API-036의 nameOnly). 받은 지원을 고를 때처럼 아는 이름을 찾을 때 쓴다. 본문까지 찾으면
 * "실업급여"에 "실업급여 수급자 제외"라고 적은 다른 정책이 먼저 나온다.
 *
 * @param phrases 이름에 이어서 나와야 하는 말. 찾는 말 전체와, 있으면 그 정식 이름
 * @param words   띄어 쓴 말. 이어서 나오지 않아도 이름과 기관 이름에 모두 있으면 찾는다("대구 청년내일저축계좌")
 */
record PolicyNameKeyword(List<String> phrases, List<String> words) {

    /** 흔히 부르는 이름과 정책의 정식 이름 */
    private static final Map<String, String> FORMAL_NAMES = Map.of(
            "실업급여", "구직급여",
            "산후도우미", "산모신생아건강관리",
            "국취제", "국민취업지원제도",
            "국장", "국가장학금",
            "케이패스", "k패스");

    /** 이름이 가까운 정도. 작을수록 가깝다 */
    private static final int SAME = 0;
    private static final int STARTS = 1;
    private static final int CONTAINS = 2;
    private static final int HAS_WORDS = 3;
    private static final int NOT_FOUND = 4;

    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern NOT_LETTERS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern BOTH_TYPES = Pattern.compile("(?<![a-z])i[^\\p{L}\\p{N}]+ii유형");
    private static final Pattern SECOND_TYPE = Pattern.compile("(?<![a-z])ii유형");
    private static final Pattern FIRST_TYPE = Pattern.compile("(?<![a-z])i유형");

    /** 글자나 숫자가 없어 찾을 수 없는 말이면 empty */
    static Optional<PolicyNameKeyword> of(String keyword) {
        String phrase = letters(keyword);
        if (phrase.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new PolicyNameKeyword(Stream.of(phrase, FORMAL_NAMES.getOrDefault(phrase, phrase)).distinct().toList(),
                Arrays.stream(SPACES.split(keyword)).map(PolicyNameKeyword::letters).filter(word -> !word.isEmpty()).toList()));
    }

    /**
     * 이름을 견줄 글자만 남긴다: 띄어쓰기와 기호를 빼고 대소문자, 전각·반각, "Ⅰ유형"과 "1유형"을 같게 한다.
     * "산모·신생아"와 "산모신생아", "K-패스"와 "K패스"처럼 같은 이름을 기관마다 다르게 적는다.
     */
    static String letters(String text) {
        String name = SPACES.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).replaceAll("").toLowerCase(Locale.ROOT);
        name = BOTH_TYPES.matcher(name).replaceAll("1유형2유형");
        name = SECOND_TYPE.matcher(name).replaceAll("2유형");
        name = FIRST_TYPE.matcher(name).replaceAll("1유형");
        return NOT_LETTERS.matcher(name).replaceAll("");
    }

    boolean matches(SearchablePolicy policy) {
        return policy.names().stream().anyMatch(name -> closeness(name, policy.organization()) < NOT_FOUND);
    }

    /** 작을수록 이름이 가깝다. 같은 정책으로 묶여 숨은 이름이 더 가까우면 그것으로 본다. */
    int closeness(SearchablePolicy policy) {
        return policy.names().stream().mapToInt(name -> closeness(name, policy.organization())).min().orElse(NOT_FOUND);
    }

    private int closeness(String name, String organization) {
        int closest = phrases.stream().mapToInt(phrase -> name.equals(phrase) ? SAME
                : name.startsWith(phrase) ? STARTS
                : name.contains(phrase) ? CONTAINS : NOT_FOUND).min().orElse(NOT_FOUND);
        boolean hasWords = words.stream().anyMatch(name::contains)
                && words.stream().allMatch(word -> name.contains(word) || organization.contains(word));
        return Math.min(closest, hasWords ? HAS_WORDS : NOT_FOUND);
    }
}
