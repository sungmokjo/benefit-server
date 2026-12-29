package com.example.benefit.domain.comparison.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 공고 글을 줄바꿈과 글머리 기호로 나눈 한 조각.
 *
 * @param text       글머리 기호를 뗀 글
 * @param mark       글머리 기호. 숫자는 '1', "가."는 '가', 줄 전체가 대괄호면 '[', 없으면 {@link #NONE}
 * @param afterBlank 앞에 빈 줄이 있으면 true
 * @param field      수집하면서 "[자격 제한]"처럼 제목을 붙여 이어 놓은 칸. 그런 제목이 없으면 빈 글
 */
record NoticePiece(String text, int mark, boolean afterBlank, String field) {

    private static final int NONE = 0;
    private static final int NOTE = '※';

    /** 수집기가 원문의 칸 이름으로 붙인 제목(한국장학재단·온통청년). 공고가 직접 쓴 대괄호 제목과 구분한다. */
    private static final Set<String> FIELDS = Set.of("성적 기준", "소득 기준", "특정 자격", "지역 거주", "자격 제한", "추천 필요 여부",
            "선발 인원", "참여 제한 대상");
    private static final Pattern BRACKETED = Pattern.compile("\\s*+\\[([^\\[\\]]{2,80})]\\s*+");

    private static final String BOXES = "∎□■▣▢◆◇◈▶▷▸►▹☞★☆ㅁ";
    private static final String CIRCLES = "○●❍◎〇◯◉ㅇ";
    private static final String NUMBERS = "①-⑳➊-➓❶-❿";
    private static final String DASHES = "\\-–‐‑－";
    private static final String STARS = "*＊";
    private static final String DOTS = "·ㆍ∙‧․･";
    private static final String SMALL = "◦∘•▪▫‣⦁✓✔";
    /** 문서 편집기의 글머리 기호가 글자로 바뀌지 않고 남은 것 */
    private static final String PRIVATE = "\\x{E000}-\\x{F8FF}\\x{F0000}-\\x{FFFFD}";

    private static final Pattern MARKS = Pattern.compile("^(?:[" + BOXES + CIRCLES + NUMBERS + DASHES + STARS + DOTS + SMALL + PRIVATE
            + "※\\s]|\\d{1,2}[.)]\\s|[가-하][.)]\\s)++");
    /**
     * 줄 안에서 문장을 나누는 곳: 글머리 기호 앞, "~다." 뒤. 줄표와 가운뎃점은 "국가장학금 · 교내장학금"처럼 이름을 잇기도 해서
     * 빈칸이 둘 이상이거나 앞에서 말이 끝났을 때만 나눈다.
     */
    private static final Pattern BREAK = Pattern.compile("(?=[∎□■▣◆◇◈▶▷▸►▹☞★☆○●❍◎◉①-⑳◦•▪▫‣✓✔※])"
            + "|(?<=[\\s.)])(?=[" + STARS + "] ?[가-힣(「])"
            + "|(?<=\\s\\s|[.:]|[.:]\\s)(?=[" + DASHES + DOTS + "] ?[가-힣(「])"
            + "|(?<=\\)|\\)\\s|(?:이상|이하|미만|경우|사람|지급|지원|가구|자)\\s)(?=[" + DASHES + "] ?[가-힣(「])"
            + "|(?<=(?:함|됨|임|음|다|불가|가능|제외)\\s)(?=[" + DASHES + DOTS + "] ?[가-힣(「])"
            + "|(?<=[다음함됨임]\\.)\\s*+(?=[가-힣])");

    /** 글을 나온 순서대로 나눈다. 기호만 있는 줄은 뺀다. */
    static List<NoticePiece> split(String text) {
        List<NoticePiece> pieces = new ArrayList<>();
        String field = "";
        boolean blank = false;
        for (String line : text == null ? new String[0] : text.split("\\R")) {
            if (line.isBlank()) {
                blank = true;
                continue;
            }
            Matcher bracketed = BRACKETED.matcher(line);
            if (bracketed.matches()) {
                String title = bracketed.group(1).strip();
                if (FIELDS.contains(title)) {
                    field = title;
                } else {
                    pieces.add(new NoticePiece(title, '[', blank, field));
                }
                blank = false;
                continue;
            }
            for (String part : BREAK.split(line)) {
                String words = part.replaceAll("\\s+", " ").strip();
                String sentence = MARKS.matcher(words).replaceFirst("").strip();
                if (!sentence.isEmpty()) {
                    pieces.add(new NoticePiece(sentence, markOf(words), blank, field));
                    blank = false;
                }
            }
        }
        return pieces;
    }

    /** 제목 조각에 딸린 항목이 끝나는 자리(그 자리는 넣지 않는다). 딸린 항목이 없으면 제목 바로 다음. */
    static int endOfItems(List<NoticePiece> pieces, int title) {
        NoticePiece heading = pieces.get(title);
        NoticePiece first = null;
        for (int i = title + 1; i < pieces.size(); i++) {
            NoticePiece piece = pieces.get(i);
            if (!piece.field.equals(heading.field) || (first == null ? !heading.leads(piece) : heading.endsAt(piece, first))) {
                return i;
            }
            first = first == null ? piece : first;
        }
        return pieces.size();
    }

    /** 제목 바로 다음 조각이 제목에 딸린 항목인지. "※ 제한 조건" 아래에는 ○가 오기도 한다. */
    private boolean leads(NoticePiece next) {
        if (mark == NONE && next.mark == NONE) {
            return !next.afterBlank;
        }
        return next.mark != mark && (mark == NOTE || next.mark == '1' || next.level() > 2 || next.level() > level());
    }

    /** 항목이 이어지다가 다른 제목이 나왔는지. 기호 없는 줄은 빈 줄 뒤에 있거나 제목과 모양이 같으면 다른 제목이고, 아니면 이어진 줄이다. */
    private boolean endsAt(NoticePiece piece, NoticePiece first) {
        if (piece.mark == NONE) {
            return piece.afterBlank || mark == NONE && !afterBlank && first.mark != NONE;
        }
        return piece.mark == mark || piece.mark != first.mark && piece.level() < Math.min(first.level(), 3);
    }

    /** 글머리 기호가 있는지 */
    boolean marked() {
        return mark != NONE;
    }

    private static int markOf(String words) {
        int mark = words.codePointAt(0);
        if (Character.isDigit(mark)) {
            return words.matches("\\d{1,2}[.)]\\s.*") ? '1' : NONE;
        }
        if (mark >= '가' && mark <= '하') {
            return words.matches("[가-하][.)]\\s.*") ? '가' : NONE;
        }
        return MARKS.matcher(words).lookingAt() ? mark : NONE;
    }

    /** 글머리 기호가 보통 쓰이는 깊이. 작을수록 큰 제목이다. */
    private int level() {
        if (mark == NONE) {
            return 7;
        }
        if (mark == '[') {
            return 0;
        }
        if (mark == '1' || mark == '가' || BOXES.indexOf(mark) >= 0) {
            return 1;
        }
        if (CIRCLES.indexOf(mark) >= 0) {
            return 2;
        }
        return mark == NOTE ? 6 : 3;
    }
}
