package com.example.benefit.domain.document.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 구비서류 원문을 줄로 나누고 줄머리 기호를 뗀다. 한국장학재단처럼 줄을 바꾸지 않고 '○', '※', '1. 2. 3.'으로 이은 원문도 나눈다.
 */
final class DocumentLines {

    /** 줄 가운데 있어도 새 항목이 시작되는 기호 */
    private static final String ITEM_MARKERS = "○●◯◎◌□■▣◇◆▷▶►▸▹▼▽◈❍☐☞※✔✓✅";
    /** 줄 처음에 있을 때만 항목 기호로 보는 글자 */
    private static final String LINE_MARKERS = ITEM_MARKERS + "ㅇ◦•▪▫⦁∘·ㆍ․‧∙*\\-–—―ㅡ_→⇒➔⤷└+~>＊￭❏:：";
    private static final String CIRCLED = "[①-⑳➀-➓❶-❿⓵-⓾㉠-㉻⑴-⒇]";
    private static final Pattern MARKERS = Pattern.compile("^\\s*(?:(?<symbol>[" + LINE_MARKERS + "]|️)|(?<circled>" + CIRCLED + "(?!\\s*[~은는과와번,)·]))"
            + "|(?<number>\\(?\\d{1,2}[.)](?!\\d))|(?<letter>\\(?[가나다라마바사아자차카타파하][.)])|(?<latin>[oO0ο](?=\\s)))\\s*");
    /** "①~⑥은 필수 제출"처럼 앞의 항목을 가리키는 번호는 뺀다. */
    private static final Pattern INLINE_CIRCLED = Pattern.compile("(?<!~\\s?)" + CIRCLED + "(?!\\s*[~은는과와번,)·])");
    private static final Pattern INLINE_NUMBER = Pattern.compile("(?<![\\d.’'(~])(\\d{1,2})\\s?[.)]\\s*(?=[가-힣(\\[<「①-⑳])");
    private static final Pattern INLINE_NOTE = Pattern.compile("(?<=\\s)[*＊]+\\s*(?=[가-힣(])|(?<=[가-힣)])[*＊]+\\s+(?=[가-힣(])");
    private static final Pattern NOTE_WORD = Pattern.compile("^(?:주\\s*[)]|참고\\s*[:)]|비고\\s*[:)])");
    private static final Pattern EMPTY = Pattern.compile("^(?:[(\\[]?(?:해당\\s*(?:사항\\s*)?없[음슴]|없음|별도\\s*(?:구비|제출)?\\s*서류\\s*없음|(?:구비|제출)\\s*서류\\s*없음)[)\\]]?[\\s.]*)?$");
    /** 온통청년 원문에 남아 있는 HTML 표기 */
    private static final Map<String, String> ENTITIES = Map.of("&middot;", "·", "&lt;", "<", "&gt;", ">", "&rarr;", "→", "&apos;", "'");
    private static final int MAX_BRACKET_LABEL = 15;
    /** 이보다 긴 줄은 잘라서 읽는다. 실제 원문의 가장 긴 줄은 372자다. 정규식이 아주 긴 줄에서 느려지거나 스택이 넘치지 않게 한다. */
    private static final int MAX_LINE_LENGTH = 1000;

    /**
     * 줄머리 기호를 뗀 한 줄.
     *
     * @param official 정부24의 '담당 공무원이 확인하는 서류' 부분
     * @param marker   줄머리 기호의 종류. 같은 기호면 같은 단계의 줄이다. 없으면 빈 글자
     * @param note     '※', '*', ':'로 시작하는 설명
     */
    record Line(boolean official, String marker, boolean note, String body) {
    }

    private DocumentLines() {
    }

    /** @param withForms 첨부파일 이름 가운데 신청인이 쓰는 서식({@link AttachedForms})도 줄로 넣을지. 나머지 파일 이름은 늘 뺀다 */
    static List<Line> split(String text, boolean withForms) {
        List<Line> lines = new ArrayList<>();
        boolean official = false;
        for (String row : joinContinued(plain(text).split("\\R"))) {
            boolean officialTitle = row.equals(DocumentSections.title(DocumentSections.OFFICIAL_CHECK));
            if (officialTitle || row.equals(DocumentSections.title(DocumentSections.IDENTITY_CHECK))) {
                official = officialTitle;
                continue;
            }
            for (String piece : pieces(row)) {
                addLine(lines, official, piece, withForms);
            }
        }
        return lines;
    }

    private static String plain(String text) {
        String plain = text.replaceAll("[\\u00A0\\u2000-\\u200B\\u3000\\uFEFF\\t]", " ");
        for (Map.Entry<String, String> entity : ENTITIES.entrySet()) {
            plain = plain.replace(entity.getKey(), entity.getValue());
        }
        return plain;
    }

    /** 괄호 안에서 끊긴 줄과, 윗줄을 설명하는 괄호만 있는 줄을 윗줄에 잇는다. */
    private static List<String> joinContinued(String[] rows) {
        List<String> joined = new ArrayList<>();
        for (String row : rows) {
            String stripped = row.strip();
            String previous = joined.isEmpty() ? "" : joined.getLast();
            boolean brokenInBracket = count(previous, '(') > count(previous, ')') && count(stripped, ')') > count(stripped, '(');
            if (brokenInBracket || (!previous.isEmpty() && explainsPrevious(stripped) && !Brackets.removeFrom(previous).contains(","))) {
                joined.set(joined.size() - 1, previous + " " + stripped);
            } else if (!previous.isEmpty() && explainsPrevious(stripped)) {
                joined.add("※ " + stripped.substring(1, stripped.length() - 1)); // 윗줄의 서류가 여럿이면 어느 것의 설명인지 모른다
            } else {
                joined.add(stripped);
            }
        }
        return joined;
    }

    /** "(행정정보공동이용 동의시 생략 가능)" 같은 설명인지. "(공통서류)", "(방문 신청)" 같은 머리말은 아니다. */
    private static boolean explainsPrevious(String row) {
        if (!row.startsWith("(") || row.length() > MAX_LINE_LENGTH || !isBracketed(row)) {
            return false;
        }
        String inside = new Brackets(row).outermost().getFirst().inside(row);
        boolean explanation = inside.length() > MAX_BRACKET_LABEL || DocumentPhrases.isOfficialCheck(inside) || DocumentPhrases.validityIn(inside).isPresent()
                || DocumentLabels.namesDocument(inside);
        return explanation && !DocumentLabels.isPlain(inside);
    }

    /** 줄 전체가 괄호 하나인지. */
    private static boolean isBracketed(String row) {
        List<Brackets.Span> brackets = new Brackets(row).outermost();
        return brackets.size() == 1 && brackets.getFirst().start() == 0 && brackets.getFirst().end() == row.length();
    }

    private static long count(String text, char c) {
        return text.chars().filter(each -> each == c).count();
    }

    private static void addLine(List<Line> lines, boolean official, String piece, boolean withForms) {
        String marker = "";
        boolean note = false;
        String body = DocumentPhrases.cut(piece, MAX_LINE_LENGTH);
        for (Matcher matcher = MARKERS.matcher(body); matcher.find(); matcher = MARKERS.matcher(body)) {
            if (marker.isEmpty()) {
                marker = kind(matcher);
            }
            note |= matcher.group("symbol") != null && "※*＊☞⤷└:：".contains(matcher.group("symbol"));
            body = body.substring(matcher.end());
        }
        body = body.replaceAll("[*＊]+$", "").strip();
        if (AttachedForms.isFileName(body)) {
            AttachedForms.nameOf(body).filter(name -> withForms).ifPresent(name -> lines.add(new Line(official, "", false, name)));
            return;
        }
        if (EMPTY.matcher(body).matches()) {
            return;
        }
        // '*'로만 이은 목록도 있다. 설명은 앞에 다른 기호의 줄이 있을 때만이다
        boolean list = marker.equals("*") && lines.stream().allMatch(line -> line.marker().equals("*") || line.official() != official);
        lines.add(new Line(official, marker, (note && !list) || NOTE_WORD.matcher(body).find(), body));
    }

    private static String kind(Matcher marker) {
        if (marker.group("circled") != null) {
            return "①";
        }
        if (marker.group("number") != null) {
            return marker.group("number").replaceAll("\\d+", "1");
        }
        if (marker.group("letter") != null) {
            return marker.group("letter").replaceAll("[가-힣]", "가");
        }
        return marker.group("latin") != null ? "ㅇ" : marker.group("symbol");
    }

    /** 줄 가운데의 항목 기호, 1부터 차례로 커지는 번호, '*' 설명 앞에서 자른다. 괄호 안에서는 자르지 않는다. */
    private static List<String> pieces(String row) {
        Brackets brackets = new Brackets(row);
        List<Integer> cuts = new ArrayList<>();
        for (int i = 1; i < row.length(); i++) {
            if (ITEM_MARKERS.indexOf(row.charAt(i)) >= 0 || (row.charAt(i) == 'ㅇ' && row.charAt(i - 1) == ' ')) {
                cuts.add(i);
            }
        }
        for (Pattern pattern : List.of(INLINE_CIRCLED, INLINE_NOTE)) {
            pattern.matcher(row).results().forEach(result -> cuts.add(result.start()));
        }
        int expected = 1;
        Matcher number = INLINE_NUMBER.matcher(row);
        while (number.find()) {
            if (brackets.isOutside(number.start()) && Integer.parseInt(number.group(1)) == expected) {
                expected++;
                cuts.add(number.start());
            }
        }
        List<String> pieces = new ArrayList<>();
        int from = 0;
        for (int cut : cuts.stream().filter(cut -> cut > 0 && brackets.isOutside(cut)).distinct().sorted().toList()) {
            pieces.add(row.substring(from, cut));
            from = cut;
        }
        pieces.add(row.substring(from));
        return pieces;
    }
}
