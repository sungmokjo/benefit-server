package com.example.benefit.domain.document.parser;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 신청 방법 글의 줄이 어느 단계인지(줄 앞의 기호와 들여쓰기), 서류를 적은 줄인지 알아본다. */
final class ApplyTextRows {

    private static final String TOP_BULLETS = "□■◇◆▶▷";
    private static final String BULLETS = "○●◎❍ㅇㅁ";
    private static final String SMALL_BULLETS = "◦•";
    static final String ALL_BULLETS = TOP_BULLETS + BULLETS + SMALL_BULLETS;

    /** 줄 앞의 기호. 제목과 같은 기호의 줄이 나오면 그 제목의 부분은 끝난 것이다. */
    private static final Pattern MARKER = Pattern.compile("^\\s*(?:([" + ALL_BULLETS + "*※<\\[(-])|\\d{1,2}([.)])|([가-하][.)]))");
    private static final String NOTES = "*※(";
    private static final int NO_MARKER = 9;
    /** 신청한 뒤에 내는 서류를 적은 말. 예: "선정 후", "사후관리", "연 1회" */
    private static final Pattern LATER = Pattern.compile("^(?:최종\\s*)?(?:선정|지급|승인|확정)\\s*(?:된\\s|되면\\s|(?:된\\s*)?(?:이?후|시)(?=[\\s,:：]))|^선정(?:자|되)|^(?:심사|접수)\\s*(?:완료\\s*)?후\\s|^사후"
            + "|(?<![가-힣])(?:매년|매월|매\\s*분기|연\\s*\\d\\s*회)");
    private static final Pattern COLON = Pattern.compile("[:：]");

    private ApplyTextRows() {
    }

    static String withoutMarker(String row) {
        return MARKER.matcher(row).replaceFirst("").strip();
    }

    /** 제목과 같은 단계의 줄인지. 기호가 같아도 더 들여 썼으면 제목 아래의 줄이다. */
    static boolean isSameLevel(String row, String title) {
        return markerOf(row).equals(markerOf(title)) && indentOf(row) <= indentOf(title);
    }

    /**
     * 제목보다 바깥 단계거나 나란한 새 항목의 줄인지. '※' 설명은 아니다.
     *
     * @param first 제목 아래에 적은 목록의 첫 줄. 제목과 같은 줄에 서류를 적었으면 null
     */
    static boolean isOutside(String row, String title, String first) {
        String marker = markerOf(row);
        if (indentOf(row) > indentOf(title) || (!marker.isEmpty() && NOTES.contains(marker)) || (first != null && marker.equals(markerOf(first)))) {
            return false;
        }
        int titleRank = !markerOf(title).isEmpty() || first == null ? rankOf(markerOf(title)) : rankOf(markerOf(first)) - 1;
        return indentOf(row) < indentOf(title) || (!marker.isEmpty() && rankOf(marker) <= titleRank);
    }

    /** 신청할 때 내는 서류만 적은 줄인지. 예: "○ 통장사본 1부", "- 대리인 : 위임장". "○ 선정 후 재학증명서 제출"은 아니다. */
    static boolean listsDocuments(String row) {
        String body = withoutMarker(row);
        if (isLater(row)) {
            return false;
        }
        Matcher colon = COLON.matcher(body);
        if (colon.find() && new Brackets(body).isOutside(colon.start())) {
            String label = body.substring(0, colon.start()).strip();
            if (!ApplyTextDocuments.namesDocument(label) && ApplyTextConditions.of(label).isEmpty() && !DocumentLabels.isPlain(label)) {
                return false; // "사후관리 : 재학증명서"
            }
            body = body.substring(colon.end());
        }
        String[] items = Brackets.removeFrom(body).split("[,，、]");
        return items.length > 0 && DocumentPhrases.looksLikeDocument(items[items.length - 1]);
    }

    static boolean isLater(String row) {
        return LATER.matcher(withoutMarker(row)).find();
    }

    static int indentOf(String row) {
        return row.length() - row.stripLeading().length();
    }

    static String markerOf(String row) {
        Matcher marker = MARKER.matcher(row);
        if (!marker.find()) {
            return "";
        }
        return marker.group(1) != null ? marker.group(1) : marker.group(2) != null ? "1" + marker.group(2) : "가";
    }

    /** 기호의 단계. 작을수록 바깥이다. */
    private static int rankOf(String marker) {
        if (marker.isEmpty()) {
            return NO_MARKER;
        }
        if (TOP_BULLETS.contains(marker) || "<[".contains(marker)) {
            return 0;
        }
        if (BULLETS.contains(marker) || marker.startsWith("1")) {
            return 1;
        }
        return marker.equals("가") ? 2 : marker.equals("-") ? 3 : 4;
    }
}
