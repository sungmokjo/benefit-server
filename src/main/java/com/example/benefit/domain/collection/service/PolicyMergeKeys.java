package com.example.benefit.domain.collection.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 원천이 달라도 같은 정책인지 알아보는 병합 키(DAT-01 자동 병합). 정책명과 기관을 정규화해 '정책명|기관'으로 잇는다.
 * <ul>
 *     <li>정책명: 호환 문자를 펴고(NFKC, 'Ⅰ' → 'I') 소문자로 바꾼 뒤 글자·숫자만 남긴다.
 *     띄어쓰기·괄호·가운뎃점만 다른 이름은 같은 이름이다. 연도·유형은 남기므로 해나 유형이 다른 정책은 합치지 않는다.</li>
 *     <li>기관: 첫 낱말(부처·기관 이름)만 쓴다. 첫 낱말이 시도이고 다음 낱말이 시·군·구면 둘을 함께 쓴다('서울특별시 마포구').
 *     그래서 이름이 같은 지자체 정책도 지역이 다르면 다른 정책이고, 부처 뒤에 붙은 부서 이름은 차이로 보지 않는다.
 *     시도·시군구 뒤의 '청'은 뗀다('마포구청' = '마포구').</li>
 * </ul>
 * 정책명이나 기관이 없으면 null이다(합치지 않는다).
 */
public final class PolicyMergeKeys {

    static final int MAX_LENGTH = 255;

    private static final Pattern NOT_LETTER_OR_DIGIT = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern SIDO = Pattern.compile(".+(특별시|광역시|특별자치시|도)");
    private static final Pattern SIGUNGU = Pattern.compile(".+[시군구]");

    private PolicyMergeKeys() {
    }

    public static String of(String name, String organization) {
        String normalizedName = normalize(name);
        String organizationKey = organizationKey(organization);
        if (normalizedName.isEmpty() || organizationKey.isEmpty()) {
            return null;
        }
        return PolicyDraft.cut(normalizedName + "|" + organizationKey, MAX_LENGTH);
    }

    static String organizationKey(String organization) {
        if (organization == null) {
            return "";
        }
        List<String> words = Arrays.stream(organization.split("\\s+"))
                .map(PolicyMergeKeys::normalize)
                .filter(word -> !word.isEmpty())
                .toList();
        if (words.isEmpty()) {
            return "";
        }
        String sido = region(words.get(0), SIDO);
        if (sido == null) {
            return words.get(0);
        }
        String sigungu = words.size() > 1 ? region(words.get(1), SIGUNGU) : null;
        return sigungu == null ? sido : sido + sigungu;
    }

    /** 지역 이름이면 끝의 '청'을 뗀 이름, 아니면 null */
    private static String region(String word, Pattern pattern) {
        String name = word.endsWith("청") ? word.substring(0, word.length() - 1) : word;
        return pattern.matcher(name).matches() ? name : null;
    }

    private static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String folded = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        return NOT_LETTER_OR_DIGIT.matcher(folded).replaceAll("");
    }
}
