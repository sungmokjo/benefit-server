package com.example.benefit.domain.documentreview.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 고유식별정보 마스킹. 읽은 직후 저장 전에 적용한다(DOC-02 처리 로직 2).
 * 주민등록번호·외국인등록번호는 성별 자리까지 남기고 뒤 6자리를, 운전면허번호는 뒤 8자리를, 여권번호는 첫 글자 뒤를 모두 가린다.
 * 사진에서 읽은 번호는 중간에 공백이 끼거나 숫자가 비슷한 영문자로 바뀌기도 해서 그런 것까지 가린다.
 */
final class IdentifierMasker {

    /** 하이픈으로 쓰이는 글자(PDF·OCR에서 붙임표·줄표·전각으로 나오기도 한다). */
    private static final String DASH = "\\s*[-\u2010-\u2015\u2212\uFF0D]\\s*";
    private static final Pattern RRN = Pattern.compile(
            "(?<!\\d)(\\d(?: ?\\d){5})" + DASH + "([1-8])(?: ?\\d){6}(?!\\d)");
    private static final Pattern RRN_NO_HYPHEN = Pattern.compile(
            "(?<!\\d)(\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01]))([1-8])\\d{6}(?!\\d)");
    /** 숫자 몇 개가 영문자로 바뀐 주민등록번호 꼴(O4O3O3-32345G7). 숫자가 {@link #MIN_DIGITS}개 이상일 때만 가린다. */
    private static final Pattern MISREAD_RRN = Pattern.compile(
            "(?<![0-9A-Za-z])[0-9A-Za-z|!]{6}" + DASH + "[0-9A-Za-z|!]{7}(?![0-9A-Za-z])");
    private static final int MIN_DIGITS = 9;
    private static final Pattern DRIVER_LICENSE = Pattern.compile(
            "(?<!\\d)(\\d{2})" + DASH + "(\\d{2})" + DASH + "\\d{6}" + DASH + "\\d{2}(?!\\d)");
    /** 여권번호: 영문 한 자리 + 숫자 8자리(M12345678), 새 여권은 네 번째 숫자 자리가 영문(M123A4567). */
    private static final Pattern PASSPORT = Pattern.compile("(?<![A-Za-z\\d])([A-Z])\\d{3}[A-Z\\d]\\d{4}(?![A-Za-z\\d])");
    /**
     * 가린 뒤(또는 원래 가려 발급된) 주민등록번호 꼴. 등본 세대원 수를 셀 때 쓴다.
     * 사진에서는 별표를 한두 개 빠뜨리거나 더 읽기도 해서, 별표가 있으면 뒷자리 수가 조금 달라도 센다.
     */
    private static final Pattern RRN_SHAPE = Pattern.compile(
            "(?<![\\d*])[\\d*]{6}" + DASH + "(?:[1-8*][\\d*]{6}|(?=\\d*\\*)[1-8*][\\d*]{3,8})(?![\\d*])");

    private IdentifierMasker() {
    }

    static Masked mask(String text) {
        String masked = RRN.matcher(text).replaceAll(match -> match.group(1).replace(" ", "") + "-" + match.group(2) + "******");
        masked = RRN_NO_HYPHEN.matcher(masked).replaceAll("$1-$2******");
        masked = MISREAD_RRN.matcher(masked).replaceAll(match -> match.group().chars().filter(Character::isDigit).count() >= MIN_DIGITS
                ? "******-*******" : Matcher.quoteReplacement(match.group()));
        masked = DRIVER_LICENSE.matcher(masked).replaceAll("$1-$2-******-**");
        masked = PASSPORT.matcher(masked).replaceAll("$1********");
        return new Masked(masked, (int) RRN_SHAPE.matcher(masked).results().count());
    }

    /** @param identifierCount 주민등록번호 꼴의 개수(등본이면 세대원 수) */
    record Masked(String text, int identifierCount) {
    }
}
