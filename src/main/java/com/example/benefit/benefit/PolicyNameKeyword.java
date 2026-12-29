package com.example.benefit.benefit;

import com.example.benefit.common.text.AidNicknames;
import com.example.benefit.domain.collection.service.PolicyRegions;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 정책 이름으로 찾는 말(API-036의 nameOnly). 받은 지원을 고를 때처럼 아는 이름을 찾을 때 쓴다. 본문까지 찾으면
 * "실업급여"에 "실업급여 수급자 제외"라고 적은 다른 정책이 먼저 나온다.
 *
 * @param phrases 이름에 이어서 나와야 하는 말. 찾는 말 전체와, 흔히 부르는 이름이 있으면 정식 이름으로 바꾼 것
 * @param words   띄어 쓴 말. 이어서 나오지 않아도 이름과 기관·지역에 모두 있으면 찾는다("대구 청년내일저축계좌")
 */
record PolicyNameKeyword(List<String> phrases, List<Word> words) {

    /** 띄어 쓴 말은 정책마다 하나씩 찾으므로 앞의 몇 개만 본다. 로그인하지 않아도 부를 수 있는 검색이다. */
    private static final int MAX_WORDS = 10;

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
        // 웹에서 붙여 넣은 공백(U+00A0)과 전각 공백도 NFKC로 바꾸면 보통 공백이 된다
        List<Word> words = SPACES.splitAsStream(Normalizer.normalize(keyword, Normalizer.Form.NFKC))
                .filter(word -> !letters(word).isEmpty())
                .distinct()
                .limit(MAX_WORDS)
                .map(Word::of)
                .toList();
        return Optional.of(new PolicyNameKeyword(spellingsOf(keyword), words));
    }

    /** 적은 그대로와, 흔히 부르는 이름이 들어 있으면 정식 이름으로 바꾼 것 */
    private static List<String> spellingsOf(String text) {
        return Stream.of(text, AidNicknames.formal(text)).map(PolicyNameKeyword::letters).distinct().toList();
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
        return policy.names().stream().anyMatch(name -> closeness(name, policy) < NOT_FOUND);
    }

    /** 작을수록 이름이 가깝다. 같은 정책으로 묶여 숨은 이름이 더 가까우면 그것으로 본다. */
    int closeness(SearchablePolicy policy) {
        return policy.names().stream().mapToInt(name -> closeness(name, policy)).min().orElse(NOT_FOUND);
    }

    private int closeness(String name, SearchablePolicy policy) {
        int closest = phrases.stream().mapToInt(phrase -> name.equals(phrase) ? SAME
                : name.startsWith(phrase) ? STARTS
                : name.contains(phrase) ? CONTAINS : NOT_FOUND).min().orElse(NOT_FOUND);
        boolean hasWords = words.stream().anyMatch(word -> word.isIn(name))
                && words.stream().allMatch(word -> word.isIn(name) || word.isPlaceOf(policy));
        return Math.min(closest, hasWords ? HAS_WORDS : NOT_FOUND);
    }

    /**
     * 띄어 쓴 말 하나.
     *
     * @param spellings     이름에서 찾을 말
     * @param organizations 기관 이름에서 찾을 말. "경북"이면 "경상북도"도 찾는다.
     *                      흔히 부르는 이름이면 비어 있다: "국장"은 "한국장학재단"에도 들어 있다
     * @param sido          시·도 이름이면 그 코드, 아니면 null. 기관 이름에 시·도가 없는 정책("구미시청년센터")도 대상 지역으로 찾는다
     */
    record Word(List<String> spellings, List<String> organizations, String sido) {

        static Word of(String text) {
            List<String> spellings = spellingsOf(text);
            String sido = PolicyRegions.ofSido(text);
            return new Word(spellings, spellings.size() > 1 ? List.of()
                    : sido == null ? spellings : List.of(spellings.getFirst(), letters(PolicyRegions.sidoName(sido))), sido);
        }

        boolean isIn(String name) {
            return spellings.stream().anyMatch(name::contains);
        }

        boolean isPlaceOf(SearchablePolicy policy) {
            return organizations.stream().anyMatch(policy.organization()::contains)
                    || sido != null && policy.regions().stream().anyMatch(region -> region.startsWith(sido));
        }
    }
}
