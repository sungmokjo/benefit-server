package com.example.benefit.domain.document.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 신청 방법 글(policies.apply_method_text)에서 서류를 적은 부분만 골라낸다. 복지로는 구비서류 자리가 없어 여기에 적는 기관이 많다.
 * <ul>
 *   <li>'구비서류 : …'처럼 제목을 단 부분. 다음 제목(지급시기, 접수처 등)이 나오기 전까지 읽는다. 원천이 줄바꿈을 없애 앞뒤 제목이 붙어 있는 글이 많다.</li>
 *   <li>제목이 없으면 '신분증, 통장사본 지참하여 방문'처럼 가져오라고 한 말.</li>
 *   <li>대리로 신청할 때만, 또는 신청마다 다르게 내는 서류는 그 말을 머리말로 달아 조건부가 되게 한다.</li>
 * </ul>
 * '구비서류를 갖추어 신청', '신청서를 제출'처럼 무엇을 준비할지 알려 주지 않는 글에서는 찾지 않는다.
 */
final class ApplyTextDocuments {

    private static final String KIND = "(?<!미)(?:구\\s?비|제\\s?출|신청|필요|필수|준비|첨부|지참|청구)";
    private static final String BULLETS = "○●◎□■◇◆▶▷❍ㅇㅁ◦•";
    private static final String TITLE = "(?:(?:필수|기본|신청|제출|필요)\\s*)?" + KIND + "\\s*할?\\s*서\\s?류[^\\S\\n]*";
    /** 뒤에 서류를 거느리는 제목의 끝: 쌍점, 닫는 괄호, 줄 끝, 바로 이어지는 목록 */
    private static final String TITLE_END = "(?:\\([^()\\n]{1,20}\\)[^\\S\\n]*)?(?:[:：;]|[>＞〉》】\\])]\\s*[:：]?|(?=\\n)|(?=\\s{1,6}-\\s)|(?=(?:1\\s?[.)]|가[.)])\\s?[가-힣]|[①○]))";
    private static final Pattern HEADING = Pattern.compile("(?<official>공무원\\s*(?:이\\s*)?확인[^\\n:：()]{0,8}서류[^\\S\\n]*)" + TITLE_END
            + "|" + TITLE + TITLE_END
            + "|" + TITLE + "[^\\n:：.]{1,30}?(?=1\\s?[.)]\\s?[가-힣])" // "필요서류(6종) 구비 후 방문1. 신청서2. 신분증"
            + "|(?<bracketed>" + TITLE + "(?:지참\\s*)?(?=\\())" // "구비서류(신분증, 등본) 지참"
            + "|준비물\\s*[:：]|(?<![가-힣]\\s?)서류\\s*[:：]");
    /** 서류 목록이 끝나고 시작되는 다른 제목. 예: "지급시기 및 지급방법", "접 수 처 :" */
    private static final String TOPIC = "(?:신청|접수|지급|지원|이용|운영|검진|처리|문의|제출|발급|선정|심사|사업|통보|입금|결정|방문|융자|서비스|상담|검사|모집|참여)\\s*(?:신청\\s*|접수\\s*)?"
            + "(?:방법|방식|기간|기한|시기|장소|기관|대상|절차|처|일시|금액|매수|요금|개시일|일자|일|마감|내용|문의|자격|주기|횟수|기준|권자|접수|안내|사항|신청|전화)";
    private static final Pattern NEXT_TOPIC = Pattern.compile("(?:" + TOPIC + "(?:\\s*및\\s*[가-힣]{2,6})?|접\\s*수\\s*처|지\\s+급|장소|기간|방법|문의|일시)\\s*(?:\\([^()\\n]{1,20}\\)\\s*)?(?:[:：]|(?=\\s{1,6}-\\s)|(?=\\n))"
            + "|비치\\s*서류|->|[→⇒➡➔]");
    /** 줄 앞의 기호. 제목과 같은 기호의 줄이 나오면 그 제목의 부분은 끝난 것이다. */
    private static final Pattern MARKER = Pattern.compile("^\\s*(?:([" + BULLETS + "*※<\\[(-])|\\d{1,2}([.)])|([가-하][.)]))");
    private static final Pattern TRAILING_MARKER = Pattern.compile("(?:[\\s" + BULLETS + "*(<\\[/-]|(?<!\\d)\\d{1,2}[.)])+$");
    private static final Pattern GLUED_DASH = Pattern.compile("(?<=[가-힣)\\d])-\\s+(?=[가-힣(])");
    /** 줄을 바꾸지 않고 이은 목록의 항목 */
    private static final Pattern INLINE_DASH = Pattern.compile("(?:^|\\s)\\s*-\\s+(?=[가-힣(])");
    private static final Pattern INLINE_LETTER = Pattern.compile("(?:^|(?<=[\\s)]))[가나다라마바사아자차][.)]\\s?(?=[가-힣])");
    /** 서류 뒤에 이어진 신청 방법. 예: "지원신청서 등 구비하여 구·군 신청" */
    private static final Pattern THEN_APPLY = Pattern.compile("(?m)\\s*[을를]?\\s*(?:구비|지참|첨부|제출)\\s?(?:하여|해서|해|한\\s?후|후)\\s[^,\\n]{1,40}$");

    private static final Pattern BRING = Pattern.compile("(?:지참|구비|첨부)(?!\\s*(?:한\\s|된|되|서류|자료|물|파일))");
    /** 가져오라는 말이 시작되는 자리 */
    private static final Pattern CLAUSE_START = Pattern.compile("[\\n:：;→⇒➡➔※*>/" + BULLETS + "]|-|[.]\\s*(?!\\d)|(?<!\\d)\\d{1,2}[.)]\\s*(?=[가-힣])");
    private static final Pattern LEAD_IN = Pattern.compile("(?:에서|에게|에|으로|로|후|하여|하고|방문|가|이|(?<!혹)은|(?<!또)는)\\s+");
    private static final Pattern ITEM_END = Pattern.compile("[,，、]|\\s및\\s");
    private static final Pattern OBJECT = Pattern.compile("\\s*[을를]\\s*$");
    private static final Pattern BRACKET_AND = Pattern.compile("(?<=\\))\\s?[와과]\\s+");
    /** 신청인이 가져오는 서류가 아닌 말. 예: "의료기관은 청구서를 첨부하여", "붙임 신청서 첨부", "관련 증명서 지참" */
    private static final Pattern NOT_BROUGHT = Pattern.compile("(?:의료\\s*기관|요양\\s*기관|병원|병·?의원|담당자|공무원)(?:은|는|이|가)\\s|^(?:붙임|별첨)|^(?:관련|각종|해당|증빙)?\\s*증명서$");

    /** 누구나 쓰는 서식. 이것만 첨부하라는 말은 무엇을 준비할지 알려 주지 않는다. 예: "청구서 및 구비서류를 첨부하여" */
    private static final Pattern FORM = Pattern.compile("(?:신청서|청구서|양식|서식)$");
    private static final Pattern URL = Pattern.compile("https?://[\\w./?=&%#:~+-]+");

    private static final Pattern PROXY = Pattern.compile("대리|위임");
    private static final Pattern PROXY_TITLE = Pattern.compile("^대리(?!.*(?:가능|불가))");
    private static final Pattern WHEN = Pattern.compile("[가-힣]\\s*시$");
    private static final int MAX_CLAUSE = 300;
    private static final int MAX_CONDITION = 40;
    /** 어느 제목 아래에 있는지 찾으려고 거슬러 올라가는 줄 수 */
    private static final int MAX_ROWS_UP = 10;
    /** 이보다 긴 글은 앞부분만 읽는다. 실제 글은 가장 길어도 몇천 자다. */
    private static final int MAX_LENGTH = 10_000;

    /** 서류를 적은 한 부분. @param title 그 서류들에 걸리는 조건이나 '공무원 확인 서류'. 없으면 빈 글 */
    private record Part(String title, String body) {
    }

    private ApplyTextDocuments() {
    }

    /** 서류를 적은 부분들. 한 줄에 한 부분씩. 없으면 빈 글. */
    static String in(String applyText) {
        if (applyText == null || applyText.isBlank()) {
            return "";
        }
        String text = URL.matcher(DocumentPhrases.cut(applyText, MAX_LENGTH)).replaceAll("");
        String sections = join(sections(text));
        return DocumentTextParser.parse(sections).isEmpty() ? join(toBring(text)) : sections;
    }

    /** 조건이 있는 부분이 하나라도 있으면 부분마다 제목 줄을 달아, 조건이 다음 부분까지 걸리지 않게 한다. */
    private static String join(List<Part> parts) {
        boolean titled = parts.stream().anyMatch(part -> !part.title().isEmpty());
        return parts.stream().map(part -> titled ? "○ " + (part.title().isEmpty() ? "구비서류" : part.title()) + ":\n" + part.body() : part.body())
                .collect(Collectors.joining("\n"));
    }

    // ---------- 제목을 단 부분 ----------

    private static List<Part> sections(String text) {
        List<Part> sections = new ArrayList<>();
        List<String> occasions = new ArrayList<>();
        Matcher heading = HEADING.matcher(text);
        int from = 0;
        while (heading.find(from)) {
            boolean bracketed = heading.group("bracketed") != null;
            int end = bracketed ? bracketEnd(text, heading.end()) : sectionEnd(text, heading);
            String body = bracketed ? insideOf(text.substring(heading.end(), end)) : text.substring(heading.end(), end);
            from = Math.max(end, heading.end());
            if (isEmptyBracket(text, heading)) {
                continue;
            }
            body = inLines(TRAILING_MARKER.matcher(body).replaceFirst(""));
            String lead = leadOf(text, heading.start());
            occasions.add(isProxy(lead) ? "" : occasionOf(lead));
            String title = heading.group("official") != null ? "공무원 확인 서류" : isProxy(lead) ? lead : proxyTitleAbove(text, heading.start());
            sections.add(new Part(title, THEN_APPLY.matcher(body).replaceAll("")));
        }
        if (occasions.stream().filter(occasion -> !occasion.isEmpty()).distinct().count() < 2) {
            return sections;
        }
        List<Part> each = new ArrayList<>(); // "참전명예수당 신청 시 제출서류 : … 사망위로금 신청 시 제출서류 : …"
        for (int i = 0; i < sections.size(); i++) {
            Part section = sections.get(i);
            each.add(section.title().isEmpty() ? new Part(occasions.get(i), section.body()) : section);
        }
        return each;
    }

    /** 줄을 바꾸지 않고 이은 목록을 항목마다 한 줄로 나눈다. 예: "구비서류 - 신분증 - 통장사본", "가. 신청서 나. 신분증" */
    private static String inLines(String body) {
        String lines = GLUED_DASH.matcher(body).replaceAll("\n- ");
        for (Pattern item : List.of(INLINE_DASH, INLINE_LETTER)) {
            Brackets brackets = new Brackets(lines);
            boolean list = item.matcher(lines).results().filter(result -> brackets.isOutside(result.start())).count() > 1;
            if (list && !lines.strip().contains("\n")) {
                String row = lines;
                lines = item.matcher(row).replaceAll(result -> (brackets.isOutside(result.start()) ? "\n" : "") + Matcher.quoteReplacement(result.group()));
            }
        }
        return lines;
    }

    /** "필요서류(전화 문의 요망)"처럼 괄호 안에 서류가 없는 말. 서류 제목이 아니다. */
    private static boolean isEmptyBracket(String text, Matcher heading) {
        return heading.group("bracketed") != null && !namesDocument(insideOf(text.substring(heading.end(), bracketEnd(text, heading.end()))));
    }

    private static String insideOf(String bracket) {
        return bracket.replaceAll("^\\(|\\)$", "");
    }

    /** 제목 바로 앞의 말. 예: "- 대리 신청 시 구비서류 :"의 "대리 신청 시" */
    private static String leadOf(String text, int start) {
        String clause = clauseBefore(text.substring(Math.max(0, start - MAX_CLAUSE), start));
        String lead = clause.substring(clause.lastIndexOf(',') + 1).strip();
        return lead.length() > MAX_CONDITION ? "" : lead;
    }

    /** 어떤 신청 때인지 적은 말. 예: "(원본 지참) 사망위로금 신청 시" → "사망위로금 신청 시". 없으면 빈 글 */
    private static String occasionOf(String lead) {
        return WHEN.matcher(lead).find() ? lead.substring(lead.lastIndexOf(')') + 1).strip() : "";
    }

    private static int bracketEnd(String text, int start) {
        int line = text.indexOf('\n', start);
        String row = text.substring(start, line < 0 ? text.length() : line);
        return new Brackets(row).outermost().stream().filter(span -> span.start() == 0).findFirst().map(span -> start + span.end()).orElse(start);
    }

    /** 다음 주제가 나오거나, 서류 줄이 끝나거나, 제목이 든 괄호가 닫히거나, 같은 단계의 다른 서류 제목이 나오는 곳. */
    private static int sectionEnd(String text, Matcher heading) {
        int titleRow = text.lastIndexOf('\n', heading.start()) + 1;
        String title = text.substring(titleRow, heading.end());
        int end = Math.min(listEnd(text, heading.end(), title), enclosingBracketEnd(text, titleRow, heading));
        Matcher next = HEADING.matcher(text).region(heading.end(), end);
        while (next.find()) {
            int row = text.lastIndexOf('\n', next.start()) + 1;
            boolean item = row > heading.end() && MARKER.matcher(text.substring(row, next.start()) + "가").replaceFirst("").strip().equals("가")
                    && !isSameLevel(text.substring(row, next.end()), title); // 목록 안의 "- 신청서류(주민센터 비치)"
            if (!item && !isEmptyBracket(text, next)) {
                String lead = isProxy(leadOf(text, next.start())) ? leadOf(text, next.start()) : occasionOf(leadOf(text, next.start()));
                return !lead.isEmpty() ? Math.max(heading.end(), text.lastIndexOf(lead, next.start())) : next.start();
            }
        }
        return end;
    }

    /** "방문 신청(구비서류 : 신분증, 견적서 등)"처럼 괄호 안에 적은 제목이면 그 괄호가 닫히는 자리. 아니면 글의 끝. */
    private static int enclosingBracketEnd(String text, int row, Matcher heading) {
        int start = Math.max(row, heading.start() - MAX_CLAUSE);
        int line = text.indexOf('\n', heading.end());
        return new Brackets(text.substring(start, line < 0 ? text.length() : line)).outermost().stream()
                .filter(span -> start + span.start() < heading.start() && heading.end() < start + span.end())
                .findFirst().map(span -> start + span.end() - 1).orElse(text.length());
    }

    private static int listEnd(String text, int start, String title) {
        Matcher topic = NEXT_TOPIC.matcher(text);
        int end = topic.find(start) ? topic.start() : text.length();
        int line = text.indexOf('\n', start);
        if (line < 0 || line > end) {
            return end;
        }
        boolean listed = text.substring(start, line).isBlank(); // 서류는 아래 줄부터 적혀 있다
        boolean nested = !listed;
        for (boolean first = true; line >= 0 && line < end; first = false) {
            int next = text.indexOf('\n', line + 1);
            String row = text.substring(line + 1, next < 0 ? text.length() : next);
            if (!row.isBlank()) {
                if (first && listed) {
                    nested = !isSameLevel(row, title);
                } else if (nested ? isSameLevel(row, title) : !DocumentLabels.namesDocument(row)) {
                    return line;
                }
            }
            line = next;
        }
        return end;
    }

    /** 제목과 같은 단계의 줄인지. 기호가 같아도 더 들여 썼으면 제목 아래의 줄이다. */
    private static boolean isSameLevel(String row, String title) {
        return markerOf(row).equals(markerOf(title)) && indentOf(row) <= indentOf(title);
    }

    private static int indentOf(String row) {
        return row.length() - row.stripLeading().length();
    }

    private static String markerOf(String row) {
        Matcher marker = MARKER.matcher(row);
        if (!marker.find()) {
            return "";
        }
        return marker.group(1) != null ? marker.group(1) : marker.group(2) != null ? "1" + marker.group(2) : "가";
    }

    // ---------- 가져오라고 한 말 ----------

    private static List<Part> toBring(String text) {
        List<Part> clauses = new ArrayList<>();
        Matcher bring = BRING.matcher(text);
        int from = 0;
        while (bring.find()) {
            String before = text.substring(Math.max(from, bring.start() - MAX_CLAUSE), bring.start());
            String clause = clauseBefore(before);
            String brought = BRACKET_AND.matcher(OBJECT.matcher(withoutLeadIn(clause)).replaceFirst("")).replaceAll(", ");
            if (saysWhatToBring(brought) && !NOT_BROUGHT.matcher(clause).find() && !NOT_BROUGHT.matcher(brought).find()) {
                int start = bring.start() - before.length() + before.lastIndexOf(clause);
                String label = labelBefore(text, start);
                clauses.add(new Part(label.isEmpty() ? proxyTitleAbove(text, start) : label, brought));
            }
            from = bring.end();
        }
        return clauses;
    }

    /** 가져올 서류 바로 앞에 쌍점이나 괄호로 적은 조건. 예: "대리 신청 시 : 위임장 지참", "법정대리인(위임장 지참)" */
    private static String labelBefore(String text, int start) {
        String row = text.substring(Math.max(text.lastIndexOf('\n', Math.max(0, start - 1)) + 1, start - MAX_CLAUSE), start).stripTrailing();
        if (row.isEmpty() || ":：(-".indexOf(row.charAt(row.length() - 1)) < 0) {
            return "";
        }
        String label = leadOf(row, row.length() - 1);
        return isProxy(label) || DocumentPhrases.conditionBefore(label).filter(label::equals).isPresent() ? label : "";
    }

    /** 닫지 않은 괄호나 앞 문장이 끝난 곳부터의 글. 예: "신청(신청서, 신분증" → "신청서, 신분증" */
    private static String clauseBefore(String text) {
        Brackets brackets = new Brackets(text);
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '(' && brackets.isOutside(i)) {
                start = i + 1;
            }
        }
        Matcher boundary = CLAUSE_START.matcher(text);
        while (boundary.find()) {
            if (brackets.isOutside(boundary.start())) {
                start = Math.max(start, boundary.end());
            }
        }
        return text.substring(start).replaceFirst("^[\\s,，、]+", "").strip();
    }

    /** 첫 서류 앞의 말을 뗀다. 예: "주민센터에 신분증, 통장사본" → "신분증, 통장사본". "대리인이 신청할 경우 위임장", "장애인은 복지카드"는 조건이라 둔다. */
    private static String withoutLeadIn(String clause) {
        Brackets brackets = new Brackets(clause);
        int end = ITEM_END.matcher(clause).results().map(MatchResult::start).filter(at -> brackets.isOutside(at) && namesDocument(clause.substring(0, at)))
                .findFirst().orElse(clause.length());
        if (PROXY.matcher(clause.substring(0, end)).find()) {
            return clause;
        }
        int start = 0;
        Matcher lead = LEAD_IN.matcher(clause).region(0, end);
        while (lead.find()) {
            if (brackets.isOutside(lead.start()) && namesDocument(clause.substring(lead.end(), end))) {
                start = lead.end();
            }
        }
        String leadIn = clause.substring(0, start).strip();
        return leadIn.matches(".*[은는]") && DocumentPhrases.namesGroup(leadIn) ? leadIn + ": " + clause.substring(start) : clause.substring(start);
    }

    /** 가져올 서류를 알려 주는 말인지. */
    private static boolean saysWhatToBring(String clause) {
        return !DocumentNames.find(clause).isEmpty() || Stream.of(ITEM_END.split(clause)).filter(ApplyTextDocuments::namesDocument)
                .anyMatch(item -> !FORM.matcher(DocumentPhrases.withoutTrailingWords(Brackets.removeFrom(item))).find());
    }

    /** 쉼표로 이은 말 가운데 특정한 서류가 있는지. "증빙 자료(가족관계증명서 등)"처럼 괄호 안에만 적은 것도 본다. */
    private static boolean namesDocument(String text) {
        return !DocumentNames.find(text).isEmpty()
                || Stream.of(ITEM_END.split(text)).anyMatch(item -> DocumentLabels.namesDocument(OBJECT.matcher(item).replaceFirst("")));
    }

    // ---------- 조건 ----------

    /** 대리로 신청할 때만의 말인지. "본인 또는 대리인"은 누구나다. */
    private static boolean isProxy(String text) {
        return PROXY.matcher(Brackets.removeFrom(text)).find() && !text.contains("본인") && !namesDocument(text);
    }

    /** 이 자리의 줄을 거느리는 윗줄이 대리 신청의 제목이면 그 제목. 예: "ㅇ 대리가입" 아래의 "- 지참서류 : …" */
    private static String proxyTitleAbove(String text, int position) {
        int start = text.lastIndexOf('\n', Math.max(0, position - 1)) + 1;
        String row = text.substring(start, position) + "가";
        for (int i = 0; i < MAX_ROWS_UP && start > 0; i++) {
            int end = start - 1;
            start = text.lastIndexOf('\n', end - 1) + 1;
            String above = text.substring(start, end);
            if (above.isBlank() || markerOf(above).equals(markerOf(row)) || indentOf(above) > indentOf(row)) {
                continue;
            }
            String title = MARKER.matcher(above).replaceFirst("").replaceFirst("[\\s:：)\\]>]+$", "").strip();
            return title.length() <= MAX_CONDITION && PROXY_TITLE.matcher(title).find() && !title.contains("본인") ? title : "";
        }
        return "";
    }
}
