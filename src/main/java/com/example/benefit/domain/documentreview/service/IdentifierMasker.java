package com.example.benefit.domain.documentreview.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 고유식별정보 마스킹. 읽은 직후 저장 전에 적용한다(DOC-02 처리 로직 2).
 * 주민등록번호·외국인등록번호는 성별 자리까지 남기고 뒤 6자리를, 운전면허번호는 뒤 8자리를 가린다.
 */
final class IdentifierMasker {

    private static final Pattern RRN = Pattern.compile("(?<!\\d)(\\d{6})\\s*-\\s*([1-8])\\d{6}(?!\\d)");
    private static final Pattern RRN_NO_HYPHEN = Pattern.compile(
            "(?<!\\d)(\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01]))([1-8])\\d{6}(?!\\d)");
    private static final Pattern DRIVER_LICENSE = Pattern.compile("(?<!\\d)(\\d{2})-(\\d{2})-\\d{6}-\\d{2}(?!\\d)");
    /** 가린 뒤(또는 원래 가려 발급된) 주민등록번호 꼴. 등본 세대원 수를 셀 때 쓴다. */
    private static final Pattern RRN_SHAPE = Pattern.compile("(?<!\\d)\\d{6}\\s*-\\s*[1-8*][\\d*]{6}(?!\\d)");

    private IdentifierMasker() {
    }

    static Masked mask(String text) {
        String masked = RRN.matcher(text).replaceAll("$1-$2******");
        masked = RRN_NO_HYPHEN.matcher(masked).replaceAll("$1-$2******");
        masked = DRIVER_LICENSE.matcher(masked).replaceAll("$1-$2-******-**");
        Matcher counter = RRN_SHAPE.matcher(masked);
        int identifiers = 0;
        while (counter.find()) {
            identifiers++;
        }
        return new Masked(masked, identifiers);
    }

    /** @param identifierCount 주민등록번호 꼴의 개수(등본이면 세대원 수) */
    record Masked(String text, int identifierCount) {
    }
}
