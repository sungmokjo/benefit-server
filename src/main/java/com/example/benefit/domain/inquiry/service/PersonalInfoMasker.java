package com.example.benefit.domain.inquiry.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 회원이 문의에 적은 전화번호·이메일·주민등록번호·계좌번호를 운영자에게 보여주기 전에 가린다(ADM-05).
 * 놓치는 것보다 더 가리는 쪽을 고른다. 날짜와 웹 주소는 답변에 필요하므로 남긴다.
 * 여러 번 되풀이하는 묶음에는 되돌아가지 않는 수량자({@code *+}, {@code {9,}+})를 쓴다. 보통 수량자는 긴 글에서 스택이 넘친다.
 */
final class PersonalInfoMasker {

    static final String MASK = "[가린 정보]";

    /** 숫자 사이에 끼워 쓰는 기호 */
    private static final String GAP = "[ \\t._-]{0,3}";
    private static final String DATE = "(?:19|20)\\d{2} ?[./-] ?(?:0?[1-9]|1[0-2]) ?[./-] ?(?:0?[1-9]|[12]\\d|3[01])(?!\\d)";

    private static final Pattern EMAIL_ID_PHONE = Pattern.compile(String.join("|",
            // 이메일. 아이디@네이버처럼 한글로 적은 것도
            "[A-Za-z0-9._%+-]++ ?@ ?(?:[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*+|[가-힣]+(?:\\.[가-힣A-Za-z]+)*+)",
            // 주민등록번호·외국인등록번호. 뒷자리를 안 적거나 별표로 가린 것도
            "(?<!\\d)\\d{6}" + GAP + "\\d{7}(?!\\d)",
            "(?<!\\d)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01]) ?- ?[1-8][\\d*xX●○]{0,6}(?!\\d)",
            // 휴대전화·집전화·070·050. +82로 적은 것과 (02) 1234-5678도
            "(?<!\\d)(?:\\+?82" + GAP + "\\(?0?\\)?|\\(?0)" + GAP
                    + "(?:2|1[016-9]|[3-6][1-5]|[5-8]0\\d?)\\)?" + GAP + "\\d{3,4}" + GAP + "\\d{4}(?!\\d)",
            // 1588-1234 같은 대표번호. 1500-2000만원 같은 금액·연도 범위는 아니다
            "(?<!\\d)1[568]\\d{2}[ .-]\\d{4}(?!\\d| ?[만원년])"));

    /** 계좌번호: 붙임표나 빈칸으로 나눠 적은 것까지 숫자 10자리 이상. 1번 그룹(웹 주소·날짜)은 가리지 않고 지나간다. */
    private static final Pattern ACCOUNT = Pattern.compile(
            "((?:https?://|www\\.)\\S+|(?<!\\d)" + DATE + ")"
                    + "|(?<!\\d)\\d(?:" + GAP + "(?!" + DATE + ")\\d){9,}+");

    private PersonalInfoMasker() {
    }

    static String mask(String text) {
        return replace(ACCOUNT, replace(EMAIL_ID_PHONE, text));
    }

    private static String replace(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(toPlain(text));
        StringBuilder masked = new StringBuilder(text.length());
        int from = 0;
        while (matcher.find()) {
            boolean keep = matcher.groupCount() > 0 && matcher.group(1) != null;
            if (!keep) {
                masked.append(text, from, matcher.start()).append(MASK);
                from = matcher.end();
            }
        }
        return masked.append(text, from, text.length()).toString();
    }

    /** 전각 글자와 여러 모양의 붙임표(휴대전화 자판의 ㅡ 포함)를 보통 글자로 바꾼다. 길이가 같아 찾은 위치를 원문에 그대로 쓴다. */
    private static String toPlain(String text) {
        StringBuilder plain = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isDigit(c)) {
                plain.append((char) ('0' + Character.digit(c, 10)));
            } else if (Character.getType(c) == Character.DASH_PUNCTUATION || c == '−' || c == 'ㅡ') {
                plain.append('-');
            } else if (c >= '！' && c <= '～') {
                plain.append((char) (c - '！' + '!'));
            } else if (Character.isSpaceChar(c)) {
                plain.append(' ');
            } else {
                plain.append(c);
            }
        }
        return plain.toString();
    }
}
