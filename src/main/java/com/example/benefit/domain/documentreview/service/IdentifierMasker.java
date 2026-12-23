package com.example.benefit.domain.documentreview.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * 고유식별정보 마스킹. 읽은 직후 저장 전에 적용한다(DOC-02 처리 로직 2).
 * 주민등록번호·외국인등록번호는 성별 자리까지 남기고 뒤 6자리를, 운전면허번호는 뒤 8자리를, 여권번호는 첫 글자 뒤를 모두 가린다.
 * 사진에서 읽은 번호는 중간에 공백이 끼거나, 하이픈이 사라지거나 다른 기호로 바뀌거나, 숫자가 비슷한 영문자로 바뀌기도 해서 그런 것까지 가린다.
 */
final class IdentifierMasker {

    /** 하이픈으로 쓰이는 글자(PDF·OCR에서 붙임표·줄표·전각으로 나오기도 한다). */
    private static final String DASH = "\\s*[-\u2010-\u2015\u2212\uFF0D]\\s*";
    private static final Pattern RRN = Pattern.compile(
            "(?<!\\d)(\\d(?: ?\\d){5})" + DASH + "([1-8])(?: ?\\d){6}(?!\\d)");
    /** 번호 가운데의 하이픈이 사진에서 바뀐 모양: 공백·줄바꿈·점·물결표 같은 기호. */
    private static final String GAP = "[^0-9A-Za-z가-힣|!*]";
    /** 앞 6자리가 생년월일인 번호. 숫자 사이에 공백이 하나씩 끼어도 된다. */
    private static final String BIRTH_DATE = "(\\d ?\\d ?(?:0 ?[1-9]|1 ?[0-2]) ?(?:0 ?[1-9]|[12] ?\\d|3 ?[01]))";
    /** 하이픈이 없거나 다른 기호로 바뀐 주민등록번호. 다른 숫자와 헷갈리지 않게 앞자리가 생년월일일 때만 가린다. */
    private static final Pattern RRN_NO_HYPHEN = Pattern.compile(
            "(?<!\\d)" + BIRTH_DATE + GAP + "{0,3}([1-8])(?: ?\\d){6}(?!\\d)");
    /** 뒷자리 숫자를 하나 빠뜨리거나 더 읽은 주민등록번호. */
    private static final Pattern RRN_MISCOUNTED = Pattern.compile(
            "(?<!\\d)" + BIRTH_DATE + DASH + "([1-8])(?:\\d{5}|\\d{7})(?!\\d)");
    /**
     * 앞자리 숫자를 하나 빠뜨리거나 한두 개 더 읽은 주민등록번호(2008303-3456789). 그만큼 넣거나 빼서 생년월일이 될 때만 가린다.
     * 앞이 다섯 자리나 여덟 자리면 우편번호·날짜 같은 다른 숫자가 많아, 사이에 기호가 있을 때만 본다.
     */
    private static final Pattern RRN_FRONT_MISCOUNTED = Pattern.compile(
            "(?<!\\d)(?<!\\d-)(\\d{7}|(?:\\d{5}|\\d{8})(?!\\s+\\d))" + GAP + "{1,3}[1-8]\\d{6}(?!\\d|-\\d)");
    /** 위와 같은데 사이가 빈칸인 번호. 우편번호·날짜와 구분할 수 없어, 주민등록번호가 나오는 서류에서만 본다. */
    private static final Pattern RRN_FRONT_MISCOUNTED_SPACED = Pattern.compile(
            "(?<!\\d)(?<!\\d-)(\\d{5}|\\d{8})\\s{1,3}[1-8]\\d{6}(?!\\d|-\\d)");
    private static final Pattern BIRTH_DATE_ONLY = Pattern.compile(BIRTH_DATE);
    private static final String HIDDEN_RRN = "******-*******";
    /** 숫자 몇 개가 영문자로 바뀐 주민등록번호 꼴(O4O3O3-32345G7). 숫자가 {@link #MIN_DIGITS}개 이상일 때만 가린다. */
    private static final Pattern MISREAD_RRN = Pattern.compile(
            "(?<![0-9A-Za-z])[0-9A-Za-z|!]{6}" + DASH + "[0-9A-Za-z|!]{7}(?![0-9A-Za-z])");
    /** 사진에서 숫자 대신 나오곤 하는, 숫자와 비슷하게 생긴 글자. */
    private static final String LOOKALIKE = "OoQDIlLiZzSsBGgqTb|!";
    /**
     * 비슷한 글자로 바뀐 데다 하이픈이나 자릿수까지 달라진 번호. 비슷한 글자가 섞였을 때만 가려,
     * 나란히 적힌 금액이나 문서번호는 그대로 둔다.
     */
    private static final Pattern MISREAD_RRN_NO_HYPHEN = Pattern.compile(
            "(?<![0-9A-Za-z])(?=[0-9]*[" + LOOKALIKE + "]|[0-9]{6}" + GAP + "{1,3}[0-9]*[" + LOOKALIKE + "])[0-9" + LOOKALIKE + "]{6}"
                    + GAP + "{1,3}[0-9" + LOOKALIKE + "]{6,8}(?![0-9A-Za-z])");
    private static final int MIN_DIGITS = 9;
    private static final Pattern DRIVER_LICENSE = Pattern.compile(
            "(?<!\\d)(\\d{2})" + GAP + "{1,5}(\\d{2})" + GAP + "{1,5}\\d(?: ?\\d){5}" + GAP + "{1,5}\\d{2}(?!\\d)");
    /** 여권번호: 영문 한 자리 + 숫자 8자리(M12345678), 새 여권은 네 번째 숫자 자리가 영문(M123A4567). */
    private static final Pattern PASSPORT = Pattern.compile("(?<![A-Za-z\\d])([A-Z])\\d(?: ?\\d){2} ?[A-Z\\d](?: ?\\d){4}(?![A-Za-z\\d])");
    /**
     * 가린 뒤(또는 원래 가려 발급된) 주민등록번호 꼴. 등본 세대원 수를 셀 때 쓴다.
     * 사진에서는 별표를 한두 개 빠뜨리거나 더 읽기도 해서, 별표가 있으면 뒷자리 수가 조금 달라도 센다.
     */
    private static final Pattern RRN_SHAPE = Pattern.compile(
            "(?<![\\d*])[\\d*]{6}" + DASH + "(?:[1-8*][\\d*]{6}|(?=\\d*\\*)[1-8*][\\d*]{3,8})(?![\\d*])");

    private IdentifierMasker() {
    }

    static Masked mask(String text) {
        String masked = keepBirthDate(RRN, text);
        masked = keepBirthDate(RRN_NO_HYPHEN, masked);
        masked = keepBirthDate(RRN_MISCOUNTED, masked);
        masked = hideNearBirthDate(RRN_FRONT_MISCOUNTED, masked);
        if (DocumentTitles.squash(text).contains("주민등록") || RRN_SHAPE.matcher(masked).find()) {
            masked = hideNearBirthDate(RRN_FRONT_MISCOUNTED_SPACED, masked);
        }
        masked = hideMisread(MISREAD_RRN, masked);
        masked = hideMisread(MISREAD_RRN_NO_HYPHEN, masked);
        masked = DRIVER_LICENSE.matcher(masked).replaceAll("$1-$2-******-**");
        masked = PASSPORT.matcher(masked).replaceAll("$1********");
        return new Masked(masked, (int) RRN_SHAPE.matcher(masked).results().count());
    }

    private static String keepBirthDate(Pattern pattern, String text) {
        return pattern.matcher(text).replaceAll(match -> match.group(1).replace(" ", "") + "-" + match.group(2) + "******");
    }

    private static String hideNearBirthDate(Pattern pattern, String text) {
        return pattern.matcher(text).replaceAll(match -> nearBirthDate(match.group(1))
                ? HIDDEN_RRN : Matcher.quoteReplacement(match.group()));
    }

    /** 숫자를 넣거나 빼서 여섯 자리로 맞추면 생년월일이 되는지. */
    private static boolean nearBirthDate(String digits) {
        if (digits.length() == 6) {
            return BIRTH_DATE_ONLY.matcher(digits).matches();
        }
        if (digits.length() > 6) {
            return IntStream.range(0, digits.length())
                    .anyMatch(i -> nearBirthDate(digits.substring(0, i) + digits.substring(i + 1)));
        }
        return IntStream.rangeClosed(0, digits.length()).anyMatch(i -> IntStream.rangeClosed(0, 9)
                .anyMatch(digit -> nearBirthDate(digits.substring(0, i) + digit + digits.substring(i))));
    }

    private static String hideMisread(Pattern pattern, String text) {
        return pattern.matcher(text).replaceAll(match -> match.group().chars().filter(Character::isDigit).count() >= MIN_DIGITS
                ? HIDDEN_RRN : Matcher.quoteReplacement(match.group()));
    }

    /** @param identifierCount 주민등록번호 꼴의 개수(등본이면 세대원 수) */
    record Masked(String text, int identifierCount) {
    }
}
