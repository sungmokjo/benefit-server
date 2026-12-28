package com.example.benefit.domain.document.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 신청 방법 글(policies.apply_method_text)에서 서류를 적은 부분만 골라낸다. 복지로는 구비서류 자리가 없어 여기에 적는 기관이 많다.
 * <ul>
 *   <li>'구비서류 : …'처럼 제목을 단 부분. 다음 제목(지급시기, 접수처 등)이 나오기 전까지 읽는다. 원천이 줄바꿈을 없애 앞뒤 제목이 붙어 있는 글이 많다.</li>
 *   <li>그 밖의 곳에 '신분증, 통장사본 지참하여 방문'처럼 가져오라고 한 말.</li>
 *   <li>대리로 신청할 때만, 일부 사람만, 또는 신청마다 다르게 내는 서류는 그 말을 머리말로 달아 조건부가 되게 한다({@link ApplyTextConditions}).</li>
 * </ul>
 * '구비서류를 갖추어 신청', '신청서를 제출'처럼 무엇을 준비할지 알려 주지 않는 글과, '의료기관 제출서류'처럼 신청인이 내지 않는 서류는 넣지 않는다.
 */
final class ApplyTextDocuments {

    private static final String KIND = "(?<![미불])(?:구\\s?비|제\\s?출|신청|필요|필수|준비|첨부|지참|청구)";
    private static final String BULLETS = ApplyTextRows.ALL_BULLETS;
    private static final String TITLE = "(?:(?:필수|기본|신청|제출|필요)\\s*)?" + KIND + "\\s*할?\\s*서\\s?류[^\\S\\n]*";
    /** 뒤에 서류를 거느리는 제목의 끝: 쌍점, 닫는 괄호, 줄 끝, 바로 이어지는 목록 */
    private static final String TITLE_END = "(?:\\([^()\\n]{1,20}\\)[^\\S\\n]*)?(?:[:：;]|[>＞〉》】\\])]\\s*[:：]?|(?=\\n)|(?=\\s{1,6}-\\s)|(?=(?:1\\s?[.)]|가[.)])\\s?[가-힣]|[①○]))";
    private static final Pattern HEADING = Pattern.compile("(?<official>(?:공무원\\s*(?:이\\s*)?확인[^\\n:：()]{0,8}|(?:제출\\s*)?불필요한?\\s*)서류[^\\S\\n]*)" + TITLE_END
            + "|" + TITLE + TITLE_END
            + "|" + TITLE + "[^\\n:：.]{1,30}?(?=1\\s?[.)]\\s?[가-힣])" // "필요서류(6종) 구비 후 방문1. 신청서2. 신분증"
            + "|(?<bracketed>" + TITLE + "(?:지참\\s*)?(?=\\())" // "구비서류(신분증, 등본) 지참"
            + "|준비물\\s*[:：]|(?<![가-힣]\\s?)서류\\s*[:：]");
    /** 제목의 괄호에 서류의 모양만 적은 말. 예: "제출서류(원본)" */
    private static final Pattern FORM_OF_DOCUMENTS = Pattern.compile("(?:원본|사본)(?:\\s*(?:및|또는|[,/·])\\s*(?:원본|사본))?");
    /** 줄 전체를 괄호로 적은 큰 제목. 예: "<사망위로금>", "[다자녀 가구]" */
    private static final Pattern BRACKETED_TITLE = Pattern.compile("\\s*[<\\[〈《【〔]([^<>\\[\\]〈〉《》【】〔〕]{2,30})[>\\]〉》】〕]\\s*");
    /** 서류 목록이 끝나고 시작되는 다른 제목. 예: "지급시기 및 지급방법", "접 수 처 :" */
    private static final String TOPIC = "(?:신청|접수|지급|지원|이용|운영|검진|처리|문의|제출|발급|선정|심사|사업|통보|입금|결정|방문|융자|서비스|상담|검사|모집|참여)\\s*(?:신청\\s*|접수\\s*)?"
            + "(?:방법|방식|기간|기한|시기|장소|기관|대상|절차|처|일시|금액|매수|요금|개시일|일자|일|마감|내용|문의|자격|주기|횟수|기준|권자|접수|안내|사항|신청|전화)";
    private static final Pattern NEXT_TOPIC = Pattern.compile("(?:" + TOPIC + "(?:\\s*및\\s*[가-힣]{2,6})?|접\\s*수\\s*처|지\\s+급|장소|기간|방법|문의|일시)\\s*(?:\\([^()\\n]{1,20}\\)\\s*)?(?:[:：]|(?=\\s{1,6}-\\s)|(?=\\n))"
            + "|비치\\s*서류|(?<arrow>->|[→⇒➡➔])");
    private static final Pattern NEXT_TITLE = Pattern.compile("(?<!\\d)\\d{1,2}[.)]\\s*([가-힣][^\\n:：,\\d]{1,30})[:：]\\s*$");
    /** 화살표가 가리키는 말의 끝 */
    private static final Pattern AFTER_ARROW = Pattern.compile("[,，、→⇒➡➔※]|->|\\s{2,}");
    private static final Pattern TRAILING_MARKER = Pattern.compile("(?:[\\s" + BULLETS + "*(<\\[/-]|(?<!\\d)\\d{1,2}[.)])+$");
    private static final Pattern GLUED_DASH = Pattern.compile("(?<=[가-힣)\\d])-\\s+(?=[가-힣(])");
    /** 줄바꿈이 사라져 앞 서류에 붙은 머리말. 예: "주민등록초본 1부외국인: …" */
    private static final Pattern GLUED_LABEL = Pattern.compile("(?<=\\d\\s?부)(?=(?!씩|를|만|와|및|이|터)[가-힣]{2,10}\\s*[:：])");
    /** 줄을 바꾸지 않고 이은 목록의 항목 */
    private static final Pattern INLINE_DASH = Pattern.compile("(?:^|\\s)\\s*-\\s+(?=[가-힣(])");
    private static final Pattern INLINE_LETTER = Pattern.compile("(?:^|(?<=[\\s)]))[가나다라마바사아자차][.)]\\s?(?=[가-힣])");
    /** 서류 뒤에 이어진 신청 방법. 예: "지원신청서 등 구비하여 구·군 신청" */
    private static final Pattern THEN_APPLY = Pattern.compile("(?m)\\s*[을를]?\\s*(?:구비|지참|첨부|제출)\\s?(?:하여|해서|해|한\\s?후|후)\\s([^,\\n]{1,40})(?<end>$)?");

    private static final Pattern BRING = Pattern.compile("(?:지참|구비|첨부)(?!\\s*(?:한\\s|된|되|서류|자료|물|파일))");
    /** 가져오지 않아도 된다는 말. 예: "지참 불필요", "첨부하지 않아도" */
    private static final Pattern NOT_NEEDED = Pattern.compile("^\\s*(?:은|는|이|가)?\\s*(?:불필요|불요|생략|면제|하지\\s*(?:않|아니)|안\\s*해도|(?:할\\s*)?필요\\s*(?:가|는)?\\s*없)");
    /** 가져오라는 말이 시작되는 자리 */
    private static final Pattern CLAUSE_START = Pattern.compile("[\\n:：;→⇒➡➔※*>/" + BULLETS + "]|-|[.]\\s*(?!\\d)|(?<!\\d)\\d{1,2}[.)]\\s*(?=[가-힣])");
    /** 앞뒤의 서류를 한 목록으로 잇는 기호 */
    private static final Pattern LIST_MARK = Pattern.compile("[\\n/" + BULLETS + "-]|\\d{1,2}[.)]\\s*");
    private static final Pattern LEAD_IN = Pattern.compile("(?:에서|에게|에|으로|로|후|하여|하고|방문|가|이|(?<!혹)은|(?<!또)는)\\s+");
    private static final Pattern ITEM_END = Pattern.compile("[,，、]|\\s및\\s");
    private static final Pattern OBJECT = Pattern.compile("\\s*[을를]\\s*$");
    private static final Pattern BRACKET_AND = Pattern.compile("(?<=\\))\\s?[와과]\\s+");
    /** 서류를 내라는 말의 끝. 그 뒤의 '지참'과는 다른 말이다. 예: "신청서 제출(읍면사무소) / 신분증 지참" */
    private static final Pattern SUBMITTED = Pattern.compile("(?:제출|작성|접수)\\s*$");
    private static final String INSTITUTION = "(?:의료\\s*기관|요양\\s*기관|병원|병·?의원|(?:시행|수행|제공)\\s*기관|담당자|공무원)";
    /** 신청인이 가져오는 서류가 아닌 말. 예: "의료기관은 청구서를 첨부하여", "붙임 신청서 첨부", "관련 증명서 지참" */
    private static final Pattern NOT_BROUGHT = Pattern.compile(INSTITUTION + "(?:은|는|이|가)\\s|^(?:붙임|별첨)|^(?:관련|각종|해당|증빙)?\\s*증명서$");
    /** 신청인이 내는 서류가 아니라는 제목. 예: "의료기관 제출서류", "제출서류(의료기관)" */
    private static final Pattern BY_INSTITUTION = Pattern.compile(INSTITUTION + "(?:용|에서|이|가|은|는|의)?$");

    /** 누구나 쓰는 서식. 이것만 첨부하라는 말은 무엇을 준비할지 알려 주지 않는다. 예: "청구서 및 구비서류를 첨부하여" */
    private static final Pattern FORM = Pattern.compile("(?:신청서|청구서|양식|서식)$");
    private static final Pattern URL = Pattern.compile("https?://[\\w./?=&%#:~+-]+");

    private static final int MAX_CLAUSE = 300;
    private static final int MAX_LABEL = 15;
    /** 어느 제목 아래에 있는지 찾으려고 거슬러 올라가는 줄 수 */
    private static final int MAX_ROWS_UP = 10;
    /** 이보다 긴 글은 앞부분만 읽는다. 실제 글은 가장 길어도 몇천 자다. */
    private static final int MAX_LENGTH = 10_000;

    /** 서류를 적은 한 부분. @param title 그 서류들에 걸리는 조건이나 '공무원 확인 서류'. 없으면 빈 글 */
    private record Part(String title, String body) {

        /** 조건은 머리말 줄로 단다. */
        private String text() {
            return title.isEmpty() ? body : "○ " + title + ":\n" + body;
        }
    }

    /** 제목을 단 부분들과 그 자리. 자리에는 신청인이 내지 않아 뺀 부분도 있다. */
    private record Sections(List<Part> parts, List<Brackets.Span> spans) {
    }

    /** 가져오라고 한 서류 목록과, 그 목록이 시작되는 자리 */
    private record Listed(int start, String text) {
    }

    private ApplyTextDocuments() {
    }

    /** 서류를 적은 부분들. 한 부분의 조건이 다른 부분에 걸리지 않게 따로 읽어야 한다. */
    static List<String> in(String applyText) {
        if (applyText == null || applyText.isBlank()) {
            return List.of();
        }
        String text = GLUED_LABEL.matcher(URL.matcher(DocumentPhrases.cut(applyText, MAX_LENGTH)).replaceAll("")).replaceAll("\n");
        Sections sections = sections(text);
        List<Part> brought = toBring(text, sections.spans());
        List<String> titled = sections.parts().stream().map(Part::text).toList();
        if (DocumentTextParser.read(titled).isEmpty()) {
            return brought.stream().map(Part::text).toList();
        }
        String known = squash(String.join("\n", titled));
        return Stream.concat(titled.stream(), brought.stream().map(part -> withoutRepeated(part, known)).filter(part -> !part.body().isEmpty()).map(Part::text)).toList();
    }

    /** 앞에 이미 적은 서류를 뺀 부분. 마스터에 있는 서류는 나중에 합쳐지므로 그대로 둔다. */
    private static Part withoutRepeated(Part part, String known) {
        Brackets brackets = new Brackets(part.body());
        List<String> items = new ArrayList<>();
        int from = 0;
        for (MatchResult end : ITEM_END.matcher(part.body()).results().filter(end -> brackets.isOutside(end.start())).toList()) {
            items.add(part.body().substring(from, end.start()));
            from = end.end();
        }
        items.add(part.body().substring(from));
        return new Part(part.title(), items.stream().filter(item -> !DocumentNames.find(item).isEmpty() || !known.contains(squash(DocumentPhrases.withoutTrailingWords(item))))
                .collect(Collectors.joining(", ")));
    }

    private static String squash(String text) {
        return text.replaceAll("\\s+", "");
    }

    // ---------- 제목을 단 부분 ----------

    private static Sections sections(String text) {
        List<Part> parts = new ArrayList<>();
        List<String> occasions = new ArrayList<>(); // 조건을 이미 아는 부분은 null
        List<Brackets.Span> spans = new ArrayList<>();
        Matcher heading = HEADING.matcher(text);
        int from = 0;
        while (heading.find(from)) {
            boolean bracketed = heading.group("bracketed") != null;
            int end = bracketed ? bracketEnd(text, heading.end()) : sectionEnd(text, heading);
            from = Math.max(end, heading.end());
            if (isEmptyBracket(text, heading)) {
                continue;
            }
            spans.add(new Brackets.Span(heading.start(), from));
            String lead = leadOf(text, heading.start());
            if (isByInstitution(lead, heading.group())) {
                continue;
            }
            String body = bracketed ? insideOf(text.substring(heading.end(), end)) : text.substring(heading.end(), end);
            body = documentsInTitle(heading.group()) + inLines(withoutNextTitle(TRAILING_MARKER.matcher(body).replaceFirst("")));
            String condition = ApplyTextConditions.of(lead);
            String title = heading.group("official") != null ? "공무원 확인 서류" : !condition.isEmpty() ? condition : conditionAbove(text, heading.start());
            parts.add(new Part(title, withoutApplying(body)));
            occasions.add(!title.isEmpty() || body.lines().noneMatch(ApplyTextDocuments::namesDocument) ? null : occasionOf(text, heading.start(), lead));
        }
        if (occasions.stream().filter(Objects::nonNull).distinct().count() < 2) {
            return new Sections(parts, spans);
        }
        for (int i = 0; i < parts.size(); i++) { // "참전명예수당 신청 시 제출서류 : … 사망위로금 신청 시 제출서류 : …"
            if (occasions.get(i) != null) {
                parts.set(i, new Part(occasions.get(i), parts.get(i).body()));
            }
        }
        return new Sections(parts, spans);
    }

    /** 어떤 신청의 서류인지. 제목 바로 앞의 말이나, 줄 전체를 괄호로 적은 윗줄의 제목("<사망위로금>"). */
    private static String occasionOf(String text, int start, String lead) {
        String occasion = ApplyTextConditions.occasionOf(lead);
        List<String> above = text.substring(0, start).lines().toList();
        for (int i = above.size() - 2; occasion.isEmpty() && i >= Math.max(0, above.size() - MAX_ROWS_UP); i--) {
            Matcher title = BRACKETED_TITLE.matcher(above.get(i));
            if (title.matches()) {
                return DocumentLabels.isPlain(title.group(1)) || HEADING.matcher(title.group(1) + ":").find() ? "" : title.group(1).strip();
            }
        }
        return occasion;
    }

    /** 줄바꿈이 사라져 목록 끝에 붙은 다음 제목을 뗀다. 예: "사망진단서 등2. 귀향구호 사업:" → "사망진단서 등" */
    private static String withoutNextTitle(String body) {
        Matcher title = NEXT_TITLE.matcher(body);
        return title.find() && title.start() > 0 && !namesDocument(title.group(1)) ? body.substring(0, title.start()) : body;
    }

    private static boolean isByInstitution(String lead, String heading) {
        return BY_INSTITUTION.matcher(insideOf(heading.replaceFirst("^[^(]*", "").replaceFirst("[^)]*$", ""))).matches()
                || (heading.strip().matches("(?:제\\s?출|신청|청구)(?s:.*)") && BY_INSTITUTION.matcher(lead).find());
    }

    /** 제목 뒤 괄호에 적은 서류. 예: "구비서류(신분증, 통장사본)"의 "신분증, 통장사본". 없으면 빈 글 */
    private static String documentsInTitle(String heading) {
        String inside = heading.contains("(") && heading.contains(")") ? heading.substring(heading.indexOf('(') + 1, heading.lastIndexOf(')')).strip() : "";
        return namesDocument(inside) && !FORM_OF_DOCUMENTS.matcher(inside).matches() ? inside + "\n" : "";
    }

    /** 서류 뒤에 이어진 신청 방법을 뗀다. 이어진 말에도 서류가 있으면 둔다. 예: "신청서 제출 후 신분증 제출" */
    private static String withoutApplying(String body) {
        return THEN_APPLY.matcher(body).replaceAll(result -> {
            String then = result.group(1);
            boolean documents = namesDocument(DocumentPhrases.withoutTrailingWords(then)) && !NOT_BROUGHT.matcher(then).find();
            return Matcher.quoteReplacement(documents ? ", " + then : result.end("end") >= 0 ? "" : result.group());
        });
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
        String before = text.substring(Math.max(0, start - MAX_CLAUSE), start);
        String clause = before.substring(clauseStart(before));
        String lead = clause.substring(clause.lastIndexOf(',') + 1).strip();
        return lead.length() > ApplyTextConditions.MAX_LENGTH ? "" : ApplyTextConditions.withoutGluedDocument(lead);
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
        boolean documentsInTitle = !documentsInTitle(heading.group()).isEmpty();
        int end = Math.min(listEnd(text, heading.end(), title, documentsInTitle), enclosingBracketEnd(text, titleRow, heading));
        Matcher next = HEADING.matcher(text).region(heading.end(), end);
        while (next.find()) {
            int row = text.lastIndexOf('\n', next.start()) + 1;
            boolean item = row > heading.end() && ApplyTextRows.withoutMarker(text.substring(row, next.start()) + "가").equals("가")
                    && !ApplyTextRows.isSameLevel(text.substring(row, next.end()), title); // 목록 안의 "- 신청서류(주민센터 비치)"
            if (!item && !isEmptyBracket(text, next)) {
                String lead = leadOf(text, next.start()); // 다음 제목에 붙은 말이라 이 목록에 넣지 않는다. "통장사본 추가 제출서류"처럼 서류가 있으면 둔다
                return lead.isEmpty() || namesDocument(lead) ? next.start() : Math.max(heading.end(), text.lastIndexOf(lead, next.start()));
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

    /** @param documentsInTitle 제목의 괄호에 서류를 적었는지 */
    private static int listEnd(String text, int start, String title, boolean documentsInTitle) {
        int end = nextTopic(text, start);
        int line = text.indexOf('\n', start);
        if (line < 0 || line > end) {
            return end;
        }
        boolean listed = !documentsInTitle && text.substring(start, line).isBlank(); // 서류는 아래 줄부터 적혀 있다
        boolean nested = !listed;
        String first = null;
        while (line >= 0 && line < end) {
            int next = text.indexOf('\n', line + 1);
            String row = text.substring(line + 1, next < 0 ? text.length() : next);
            if (!row.isBlank()) {
                if (listed && first == null) {
                    first = row;
                    nested = !ApplyTextRows.isSameLevel(row, title);
                } else if (nested ? endsNested(row, title, first) : (!DocumentLabels.namesDocument(row) || ApplyTextRows.isLater(row)) && !listGoesOn(text, next, row)) {
                    return line;
                }
            }
            line = next;
        }
        return end;
    }

    private static boolean endsNested(String row, String title, String first) {
        return ApplyTextRows.isSameLevel(row, title) || (ApplyTextRows.isOutside(row, title, first) && !ApplyTextRows.listsDocuments(row));
    }

    /** 서류가 아닌 줄 바로 다음에 같은 모양의 서류 줄이 또 있는지. 예: "- 신청서 - 계좌번호 - 신분증" */
    private static boolean listGoesOn(String text, int line, String row) {
        while (line >= 0) {
            int next = text.indexOf('\n', line + 1);
            String following = text.substring(line + 1, next < 0 ? text.length() : next);
            if (!following.isBlank()) {
                return !ApplyTextRows.isLater(row) && ApplyTextRows.isSameLevel(following, row) && ApplyTextRows.listsDocuments(following);
            }
            line = next;
        }
        return false;
    }

    /** 다음 주제가 시작되는 자리. 서류를 설명하는 괄호 안의 말("신청서(접수처: 주민센터)")과 서류로 이어지는 화살표는 뺀다. */
    private static int nextTopic(String text, int start) {
        Matcher topic = NEXT_TOPIC.matcher(text);
        int row = start;
        int rowEnd = -1;
        Brackets brackets = null;
        for (int from = start; topic.find(from); from = topic.end()) {
            if (topic.start() >= rowEnd) {
                row = Math.max(start, text.lastIndexOf('\n', topic.start() - 1) + 1);
                int line = text.indexOf('\n', topic.start());
                rowEnd = line < 0 ? text.length() : line;
                brackets = new Brackets(text.substring(row, rowEnd));
            }
            boolean toDocument = topic.group("arrow") != null && leadsToDocument(text.substring(topic.end(), Math.min(rowEnd, topic.end() + MAX_CLAUSE)));
            if (brackets.isOutside(topic.start() - row) && !toDocument) {
                return topic.start();
            }
        }
        return text.length();
    }

    private static boolean leadsToDocument(String afterArrow) {
        String target = AFTER_ARROW.split(afterArrow.stripLeading(), 2)[0];
        return !target.contains(":") && DocumentPhrases.looksLikeDocument(target); // "→ 구비서류 : 신분증"은 다른 제목이다
    }

    // ---------- 가져오라고 한 말 ----------

    /** @param sections 이미 읽은 부분. 그 안의 말은 다시 읽지 않는다 */
    private static List<Part> toBring(String text, List<Brackets.Span> sections) {
        List<Part> clauses = new ArrayList<>();
        Matcher bring = BRING.matcher(text);
        int from = 0;
        while (bring.find()) {
            int at = bring.start();
            boolean read = sections.stream().anyMatch(span -> span.start() <= at && at < span.end());
            int start = Math.max(Math.max(from, at - MAX_CLAUSE), sections.stream().mapToInt(Brackets.Span::end).filter(end -> end <= at).max().orElse(0));
            from = bring.end();
            if (read || NOT_NEEDED.matcher(text).region(bring.end(), text.length()).find()) {
                continue;
            }
            String before = text.substring(start, at);
            String nearest = before.substring(clauseStart(before)).strip();
            if (NOT_BROUGHT.matcher(nearest).find() || DocumentPhrases.isOfficialCheck(nearest)) {
                continue;
            }
            Listed listed = listAtEnd(before);
            String brought = BRACKET_AND.matcher(OBJECT.matcher(listed.text()).replaceFirst("")).replaceAll(", ");
            if (saysWhatToBring(brought) && !NOT_BROUGHT.matcher(brought).find()) {
                String label = labelBefore(text, start + listed.start());
                clauses.add(new Part(label.isEmpty() ? conditionAbove(text, start + listed.start()) : label, brought));
            }
        }
        return clauses;
    }

    /** 가져올 서류 바로 앞에 쌍점이나 괄호로 적은 조건. 예: "대리 신청 시 : 위임장 지참", "법정대리인(위임장 지참)", "장애인 : 복지카드 지참" */
    private static String labelBefore(String text, int start) {
        String row = text.substring(Math.max(text.lastIndexOf('\n', Math.max(0, start - 1)) + 1, start - MAX_CLAUSE), start).stripTrailing();
        return row.isEmpty() || ":：(-".indexOf(row.charAt(row.length() - 1)) < 0 ? "" : ApplyTextConditions.of(leadOf(row, row.length() - 1));
    }

    /** 닫지 않은 괄호나 앞 문장이 끝난 곳부터의 글이 시작되는 자리. 예: "신청(신청서, 신분증" → "신청서, 신분증" */
    private static int clauseStart(String text) {
        int start = openBracket(text);
        Matcher boundary = CLAUSE_START.matcher(text);
        Brackets brackets = new Brackets(text);
        while (boundary.find()) {
            if (brackets.isOutside(boundary.start())) {
                start = Math.max(start, boundary.end());
            }
        }
        return afterSpaces(text, start);
    }

    /** 닫지 않은 마지막 괄호의 바로 뒤. 없으면 0 */
    private static int openBracket(String text) {
        Brackets brackets = new Brackets(text);
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '(' && brackets.isOutside(i)) {
                start = i + 1;
            }
        }
        return start;
    }

    private static int afterSpaces(String text, int start) {
        int at = start;
        while (at < text.length() && (Character.isWhitespace(text.charAt(at)) || ",，、".indexOf(text.charAt(at)) >= 0)) {
            at++;
        }
        return at;
    }

    /**
     * 글의 끝에 적은 서류 목록. 나누는 기호 앞도 서류면 같은 목록으로 잇고, 첫 서류 앞의 말은 뗀다.
     * 예: "신분증/통장사본", "1. 신분증 2. 통장사본", "내국인: 신분증 외국인: 외국인등록증"
     */
    private static Listed listAtEnd(String text) {
        int start = clauseStart(text);
        String list = text.substring(start).strip();
        if (!namesDocument(list)) {
            return new Listed(start, withoutLeadIn(list));
        }
        Brackets brackets = new Brackets(text);
        int open = openBracket(text);
        int clause = start;
        List<MatchResult> marks = CLAUSE_START.matcher(text).results().filter(mark -> mark.start() >= open && mark.end() <= clause && brackets.isOutside(mark.start())).toList();
        List<String> separators = new ArrayList<>(); // 아직 앞의 서류를 찾지 못한 기호들
        boolean labeled = false;
        String first = list;
        String rest = "";
        for (int i = marks.size() - 1; i >= 0; i--) {
            String mark = marks.get(i).group();
            int from = afterSpaces(text, i == 0 ? open : marks.get(i - 1).end());
            String before = text.substring(Math.min(from, marks.get(i).start()), marks.get(i).start()).strip();
            boolean label = ":：".contains(mark);
            if (!label && !LIST_MARK.matcher(mark).matches()) {
                break;
            }
            separators.add(mark);
            if (before.isEmpty()) {
                continue;
            }
            boolean listed = label ? before.length() <= MAX_LABEL && !namesDocument(before) && (labeled || endsWithDocument(text.substring(open, from).replaceFirst("[\\s" + BULLETS + "-]+$", "")))
                    : endsWithDocument(before) && isSameList(text, from, start);
            if (!listed) {
                break;
            }
            labeled |= label;
            rest = (label ? ": " : separators.equals(List.of("/")) ? ", " : "\n") + first + rest;
            first = before;
            start = from;
            separators.clear();
        }
        return new Listed(start, withoutLeadIn(first) + rest);
    }

    /** 다른 줄에 적었으면 줄 앞의 기호가 같은지. "○ 신청서\n※ 신분증 지참"은 서로 다른 이야기다. */
    private static boolean isSameList(String text, int before, int after) {
        int row = text.lastIndexOf('\n', before - 1) + 1;
        int nextRow = text.lastIndexOf('\n', after - 1) + 1;
        return row == nextRow || ApplyTextRows.markerOf(text.substring(row)).equals(ApplyTextRows.markerOf(text.substring(nextRow)));
    }

    /** 끝이 서류 이름인지. 예: "외국인: 신분증과 주민등록초본 1부" */
    private static boolean endsWithDocument(String text) {
        String[] items = ITEM_END.split(text);
        String last = items.length == 0 ? "" : items[items.length - 1];
        return DocumentPhrases.looksLikeDocument(last) && !SUBMITTED.matcher(Brackets.removeFrom(last)).find() && !NOT_BROUGHT.matcher(text.strip()).find();
    }

    /** 첫 서류 앞의 말을 뗀다. 예: "주민센터에 신분증, 통장사본" → "신분증, 통장사본". "대리인이 신청할 경우 위임장", "장애인은 복지카드"는 조건이라 둔다. */
    private static String withoutLeadIn(String clause) {
        Brackets brackets = new Brackets(clause);
        int end = ITEM_END.matcher(clause).results().map(MatchResult::start).filter(at -> brackets.isOutside(at) && namesDocument(clause.substring(0, at)))
                .findFirst().orElse(clause.length());
        if (ApplyTextConditions.namesProxy(clause.substring(0, end))) {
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
    static boolean namesDocument(String text) {
        return !DocumentNames.find(text).isEmpty()
                || Stream.of(ITEM_END.split(text)).anyMatch(item -> DocumentLabels.namesDocument(OBJECT.matcher(item).replaceFirst("")));
    }

    // ---------- 윗줄의 조건 ----------

    /** 이 자리의 줄을 거느리는 윗줄이 대리 신청이나 대상을 적은 제목이면 그 제목. 예: "ㅇ 대리가입" 아래의 "- 지참서류 : …" */
    private static String conditionAbove(String text, int position) {
        int start = text.lastIndexOf('\n', Math.max(0, position - 1)) + 1;
        String row = text.substring(start, position) + "가";
        for (int i = 0; i < MAX_ROWS_UP && start > 0; i++) {
            int end = start - 1;
            start = text.lastIndexOf('\n', end - 1) + 1;
            String above = text.substring(start, end);
            if (above.isBlank() || ApplyTextRows.markerOf(above).equals(ApplyTextRows.markerOf(row)) || ApplyTextRows.indentOf(above) > ApplyTextRows.indentOf(row)) {
                continue;
            }
            String title = ApplyTextRows.withoutMarker(above).replaceFirst("[\\s:：\\]>]+$", "");
            return ApplyTextConditions.of(title.contains("(") ? title : title.replaceFirst("\\)$", "").strip());
        }
        return "";
    }
}
