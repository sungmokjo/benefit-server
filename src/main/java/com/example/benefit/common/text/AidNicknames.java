package com.example.benefit.common.text;

import java.text.Normalizer;
import java.util.Map;
import java.util.regex.Pattern;

/** 흔히 부르는 지원 이름과 정책의 정식 이름. 이름으로 정책을 찾을 때와, 회원이 이름만 적은 받은 지원을 공고와 견줄 때 함께 쓴다. */
public final class AidNicknames {

    private static final Map<String, String> FORMAL_NAMES = Map.of(
            "실업급여", "구직급여",
            "산후도우미", "산모신생아 건강관리",
            "국취제", "국민취업지원제도",
            "국장", "국가장학금",
            "케이패스", "K-패스");

    private static final Pattern NOT_LETTERS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern WORD = Pattern.compile("\\p{L}+");

    private AidNicknames() {
    }

    /** 흔히 부르는 이름을 정식 이름으로 바꾼 말. "실업 급여" → "구직급여", "국장 1유형" → "국가장학금 1유형". 그런 이름이 없으면 바꾸지 않는다. */
    public static String formal(String name) {
        String text = Normalizer.normalize(name, Normalizer.Form.NFKC);
        String whole = FORMAL_NAMES.get(NOT_LETTERS.matcher(text).replaceAll(""));
        return whole != null ? whole : WORD.matcher(text).replaceAll(word -> FORMAL_NAMES.getOrDefault(word.group(), word.group()));
    }
}
