package com.example.benefit.domain.document.parser;

import com.example.benefit.domain.document.entity.DocumentRequirement;
import com.example.benefit.domain.document.parser.Brackets.Span;
import com.example.benefit.domain.document.parser.DocumentLabels.Labeled;
import com.example.benefit.domain.document.parser.DocumentLines.Line;
import com.example.benefit.domain.document.parser.DocumentNames.Mention;
import com.example.benefit.domain.document.parser.FoundDocuments.Found;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 수집한 구비서류 원문(policies.documents_text)을 서류 항목으로 나눈다(DOC-01 처리 로직 1~3). 거기에 서류가 없으면 신청 방법 글에서 찾는다({@link ApplyTextDocuments}).
 * <ul>
 *   <li>서류 마스터에 있는 이름을 찾아 연결하고({@link DocumentNames}), 같은 서류가 여러 번 나오면 하나로 합친다.</li>
 *   <li>'해당자에 한함', '대리 신청 시' 같은 말이 붙은 서류는 조건부로 두고 조건 문구는 원문 그대로 둔다. '(선택)'은 선택.</li>
 *   <li>정부24의 '담당 공무원이 확인하는 서류'와 '행정정보 공동이용 동의 시 생략'은 공무원 확인 서류로 둔다.</li>
 *   <li>유효기간은 원문에 적혀 있을 때만 둔다(추정 금지).</li>
 *   <li>'등본 또는 초본', '증빙서류(가족관계증명서 등)'처럼 무엇을 내야 하는지 모호하면 원문을 보여주고 기관 확인 필요로 둔다.</li>
 *   <li>마스터에 없는 서류(신청서, 사업계획서 등)는 '그 밖의 서류' 한 줄에 원문 그대로 모은다. 빼 버리면 목록이 다 된 것처럼 보인다.</li>
 * </ul>
 * 서류를 하나도 찾지 못한 원문은 한 번 더 너그럽게 읽는다(괄호 안에만 적은 서류, 복지로의 첨부 서식 등). 처음부터 그러면 안내 문장까지 서류로 들어간다.
 * '해당없음'이나 '공고문 참고'처럼 서류가 적혀 있지 않은 원문은 빈 목록이 된다.
 */
public final class DocumentTextParser {

    private static final Pattern SEPARATOR = Pattern.compile("\\s*[,，、;]\\s*|\\s*/\\s*|\\s*및\\s*|[·ㆍ](?=\\s?[가-힣])|(?<=[서증본원])\\s?[와과]\\s|\\s*\\+\\s*|\\s-\\s");
    private static final Pattern STRONG_SEPARATOR = Pattern.compile("\\s+/\\s+");
    private static final Pattern AGENT = Pattern.compile("(?:대리\\s*신청인|대리\\s*신청자|대리인|대리자|수임자|수임인|위임받은\\s*(?:자|사람|분))(?:의)?\\s*(?:본인)?\\s*$");
    private static final Pattern APPLICANT = Pattern.compile("(?<!대리)(?<!대리\\s)신청인|(?<!대리)(?<!대리\\s)신청자|본인");
    /** 괄호 안에서 서류의 종류나 모양만 정하는 말. 다른 서류가 아니다. */
    private static final Pattern QUALIFIER = Pattern.compile("(?:[가-힣]{0,6}\\s*)?(?:상세|일반|특정|전체|전부|원본|사본|발급본|발행본|발급분|기재|표기|포함|공개|명의|기준|확인용|제출용|확정일자.*)?\\s*(?:증명서|증명|원본|사본)?");
    private static final Pattern PARTICLE = Pattern.compile("^(?:은|는)\\s+");

    /** 앞의 줄들이 만든 단계. 머리말이면 그 뜻(scope)이 아래 줄의 서류에 걸린다. */
    private record Level(String marker, Scope scope, boolean heading) {
    }

    private static final Pattern QUOTES = Pattern.compile("[\"“”‘’]");

    /** 너그럽게 읽는지. 서류를 하나도 찾지 못한 원문에만 쓴다. */
    private final boolean lenient;
    private final FoundDocuments documents = new FoundDocuments();
    private final List<Level> levels = new ArrayList<>();
    private boolean official;
    private Level lastItemLevel;
    /** 지금 읽는 줄 바로 아래의 설명 줄이 서류를 적었는지. 예: "- 학교에 소속된 경우 ☞ 재학증명서" */
    private boolean explained;

    private DocumentTextParser(boolean lenient) {
        this.lenient = lenient;
    }

    public static List<ParsedDocument> parse(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return read(List.of(text)).merge();
    }

    /** 글마다 따로 읽어 찾은 서류를 잇는다. 어느 글에서도 찾지 못하면 한 번 더 너그럽게 읽는다. */
    static FoundDocuments read(List<String> texts) {
        FoundDocuments documents = read(texts, false);
        return documents.isEmpty() && texts.stream().noneMatch(DocumentPhrases::saysNothingToSubmit) ? read(texts, true) : documents;
    }

    private static FoundDocuments read(List<String> texts, boolean lenient) {
        return texts.stream().map(text -> read(text, lenient)).reduce(new FoundDocuments(), FoundDocuments::with);
    }

    /**
     * 구비서류 원문에 서류가 없으면 신청 방법 글에 적힌 서류({@link ApplyTextDocuments})로 채운다.
     * 첨부 서식만 있는 원문(복지로)은 그 서식 뒤에 신청 방법 글의 서류를 잇는다. 원문이 낼 서류가 없다고 적었으면 그대로 빈 목록이다.
     * 원문이 공고문이나 붙임파일을 보라고 했으면 신청 방법 글의 서류가 전부가 아닐 수 있어, 그 말을 '그 밖의 서류'로 함께 보여주고 기관 확인 필요로 둔다.
     */
    public static List<ParsedDocument> parse(String documentsText, String applyText) {
        List<ParsedDocument> documents = parse(documentsText);
        List<String> forms = AttachedForms.namesIn(documentsText);
        if ((!documents.isEmpty() && forms.isEmpty()) || (documentsText != null && DocumentPhrases.saysNothingToSubmit(documentsText))) {
            return documents;
        }
        FoundDocuments applied = read(ApplyTextDocuments.in(applyText));
        if (applied.isEmpty()) {
            return documents;
        }
        List<String> others = AttachedForms.missingFrom(applied.unmatchedNames(), forms);
        List<ParsedDocument> found = (others.isEmpty() ? applied : read(List.of(String.join("\n", others))).with(applied)).merge();
        return DocumentPhrases.elsewhere(documentsText).map(place -> withPlace(found, place)).orElse(found);
    }

    /** @param place 서류를 확인하라고 한 곳. 예: "해당 사업 공고 참조" */
    private static List<ParsedDocument> withPlace(List<ParsedDocument> documents, String place) {
        Stream<ParsedDocument> found = documents.stream().map(ParsedDocument::askingAgency);
        if (documents.stream().anyMatch(document -> document.name().equals(DocumentNames.OTHER))) {
            return found.toList();
        }
        return Stream.concat(found, Stream.of(new ParsedDocument(DocumentNames.OTHER, DocumentRequirement.CONDITIONAL, place, false, true, null, place))).toList();
    }

    private static FoundDocuments read(String text, boolean lenient) {
        DocumentTextParser parser = new DocumentTextParser(lenient);
        List<Line> lines = DocumentLines.split(text, lenient);
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            Line next = lines.stream().skip(i + 1L).filter(following -> !following.note()).findFirst()
                    .filter(following -> following.official() == line.official()).orElse(null);
            parser.explained = i + 1 < lines.size() && lines.get(i + 1).note() && DocumentLabels.namesDocument(lines.get(i + 1).body());
            parser.read(line, next);
        }
        return parser.documents;
    }

    // ---------- 줄과 머리말 ----------

    private void read(Line line, Line next) {
        if (line.official() != official) {
            official = line.official();
            levels.clear();
        }
        Labeled labeled = DocumentLabels.split(line.body());
        boolean heading = labeled.rest().isEmpty() || isHeading(labeled.rest(), line, next);
        Scope own = labeled.labels().stream().map(DocumentLabels::scopeOf).reduce(Scope.NONE, Scope::plus);
        if (heading) {
            Scope scope = labeled.rest().isEmpty() ? own : own.plus(DocumentLabels.scopeOf(labeled.rest()));
            if (!DocumentLabels.isNotLabel(line.body()) && !(line.note() && scope.equals(Scope.NONE))) { // "※ 필수사항"은 윗줄의 설명이다
                leaveLevels(line.marker(), true, next);
                levels.add(new Level(line.marker(), scope, true));
            }
            return;
        }
        leaveLevels(line.marker(), false, next);
        Level level = new Level(line.marker(), Scope.NONE, false);
        levels.add(level);
        if (own.choice() != null || (DocumentPhrases.isOpenEndedList(labeled.rest()) && labeled.labels().stream().anyMatch(DocumentTextParser::isCategory))) {
            own = own.plus(Scope.choice(line.body().startsWith("(") && labeled.labels().size() == 1 ? labeled.labels().getFirst() + ": " + labeled.rest() : line.body())); // "예: 신분증, 등본 등", "소득 증빙서류: 소득금액증명원 등"
        }
        readBody(labeled.rest(), levels.stream().map(Level::scope).reduce(new Scope(official, line.note(), false, null, List.of(), null), Scope::plus).plus(own), line, level);
    }

    private static boolean isCategory(String label) {
        return DocumentLabels.isCategory(label) && !DocumentLabels.isPlain(label);
    }

    /** 바로 위 서류의 아래 단계에 있는지. */
    private boolean followsItem() {
        return levels.stream().anyMatch(level -> level == lastItemLevel);
    }

    /** ':'나 괄호가 없어도 서류를 거느리면 머리말이다. 예: "○ 신청인 제출서류", "2. 대리인 신청 시", "○ 신입생 ○ 합격증명서" */
    private boolean isHeading(String body, Line line, Line next) {
        if (!DocumentNames.find(body).isEmpty()) {
            return false;
        }
        boolean conditionOnly = DocumentPhrases.isConditionOnly(body);
        if (next == null || (conditionOnly && explained)) {
            return conditionOnly && explained;
        }
        boolean children = hasChildren(line, next);
        boolean sibling = next.marker().equals(line.marker());
        if (DocumentPhrases.isOfficialCheck(Brackets.removeFrom(body))) {
            return children || (sibling && !line.note());
        }
        if (lenient && segments(body, List.of()).size() > 1 && namesDocuments(body, List.of())) { // "참가신청서, 개인정보 동의서, 공연 동영상 등"
            return false;
        }
        if (DocumentLabels.isGeneric(body) || (conditionOnly && body.endsWith("서류"))) { // "공통서류", "대리 신청 시 추가 서류"
            return true;
        }
        if (body.length() > DocumentLabels.MAX_LENGTH || DocumentPhrases.isSentence(body)) {
            return false;
        }
        if (DocumentPhrases.looksLikeDocument(body)) {
            return children && DocumentLabels.isCategory(body) && DocumentLabels.namesDocument(next.body()); // "소득 증빙서류" 아래의 "- 수급자 증명서"
        }
        return children || (sibling && conditionOnly && !DocumentPhrases.isConditionOnly(next.body()));
    }

    private boolean hasChildren(Line line, Line next) {
        return next != null && !next.marker().equals(line.marker())
                && levels.stream().takeWhile(level -> !level.marker().equals(line.marker())).noneMatch(level -> level.marker().equals(next.marker()));
    }

    /** 같은 기호의 앞 줄로 돌아가 그 아래 단계를 끝낸다. 머리말과 같은 기호로 이어지는 줄은 머리말의 아래로 본다. */
    private void leaveLevels(String marker, boolean heading, Line next) {
        for (int i = 0; i < levels.size(); i++) {
            if (!levels.get(i).marker().equals(marker)) {
                continue;
            }
            boolean underHeading = !heading && levels.get(i).heading() && (i == levels.size() - 1 || levels.get(i + 1).marker().equals(marker));
            levels.subList(underHeading ? i + 1 : i, levels.size()).clear();
            return;
        }
        for (int i = 0; heading && next != null && i < levels.size(); i++) {
            if (levels.get(i).marker().equals(next.marker())) { // "- 졸업증명서 (해당자에 한함) - 자격증": 머리말이 다음 줄과 같은 단계의 앞 줄들을 끝낸다
                levels.subList(i, levels.size()).clear();
                return;
            }
        }
    }

    private void readBody(String body, Scope scope, Line line, Level level) {
        List<Mention> mentions = DocumentNames.find(body);
        if (mentions.isEmpty() && !namesDocuments(body, mentions)) {
            if (DocumentPhrases.isAboutEveryDocument(line.body()) && DocumentPhrases.validityIn(body).isPresent()) {
                documents.setCommonValidity(DocumentPhrases.validityIn(body).get());
            } else {
                readRemark(body);
            }
            return;
        }
        if (!line.note() || !followsItem()) {
            documents.startLine();
            lastItemLevel = level;
        }
        readItems(body, scope, line.body());
        if (line.note() && DocumentPhrases.isOfficialCheck(body)) {
            documents.last().forEach(Found::checkedByOfficial);
        }
    }

    /** 마스터에 없는 서류라도 적은 줄인지. */
    private boolean namesDocuments(String body, List<Mention> mentions) {
        return segments(body, mentions).stream().map(segment -> cut(body, segment))
                .anyMatch(segment -> DocumentPhrases.looksLikeDocument(segment) || (lenient && namesLoosely(segment)));
    }

    /** 끝말은 서류가 아니어도 서류를 적은 말인지. 예: "제출 서류(사업계획서 등)", "학업계획서 작성하여 제출", "자동차등록증 또는 스티커" */
    private static boolean namesLoosely(String text) {
        if (DocumentPhrases.isOfficialCheck(text)) {
            return false; // "공무원 확인가능 서류(신청인 미제출 서류)"
        }
        String name = QUOTES.matcher(DocumentPhrases.withoutInstruction(text)).replaceAll("");
        String outside = Brackets.removeFrom(name).strip();
        return namesUnmatched(outside)
                || (!outside.isEmpty() && new Brackets(name).outermost().stream().anyMatch(span -> namesUnmatched(span.inside(name))))
                || (DocumentPhrases.isAlternative(outside) && Stream.of(DocumentPhrases.alternatives(outside)).anyMatch(DocumentTextParser::namesUnmatched));
    }

    /** 서류 이름이 없는 줄은 바로 위 서류의 조건·유효기간·공무원 확인이다. */
    private void readRemark(String text) {
        if (!followsItem()) {
            return;
        }
        if (DocumentPhrases.isOfficialCheck(text)) {
            documents.last().forEach(Found::checkedByOfficial);
            return;
        }
        DocumentPhrases.validityIn(text).ifPresent(validity -> documents.last().forEach(item -> item.validFor(validity)));
        if (DocumentPhrases.isConditionOnly(text)) {
            documents.addConditionToLast(text);
        }
    }

    // ---------- 서류 ----------

    private void readItems(String body, Scope scope, String source) {
        List<Mention> mentions = DocumentNames.find(body);
        List<Span> segments = segments(body, mentions);
        Scope lineScope = scope;
        if (segments.size() > 1 && isChoice(body)) {
            String[] parts = STRONG_SEPARATOR.split(body);
            if (parts.length > 1 && body.contains(",")) { // "신청서 / 등본, 초본, 학생증 중 택1"
                for (String part : parts) {
                    readItems(part, scope, source);
                }
                return;
            }
            lineScope = scope.plus(Scope.choice(body));
        }
        for (int i = 0; i < segments.size(); i++) {
            String segment = cut(body, segments.get(i));
            Labeled labeled = DocumentLabels.split(segment);
            Scope own = labeled.labels().stream().map(DocumentLabels::scopeOf).reduce(Scope.NONE, Scope::plus);
            String text = labeled.rest().isEmpty() ? segment : labeled.rest();
            Optional<String> leading = leadingCondition(text);
            if (i == 0 && leading.isPresent()) {
                lineScope = lineScope.plus(Scope.condition(leading.get())); // "대리인 신청 시 위임장, 대리인 신분증": 그 줄의 서류 모두에 걸린다
            }
            readSegment(text, lineScope.plus(own), source);
        }
    }

    /** 줄 전체가 여럿 중 하나를 고르라는 말인지. 예: "등본, 초본 중 택1", "등본, 의뢰서 (해당 사항 중 1개)" */
    private static boolean isChoice(String body) {
        List<Span> brackets = new Brackets(body).outermost();
        return DocumentPhrases.isChoice(Brackets.removeFrom(body))
                || (!brackets.isEmpty() && brackets.getLast().end() >= body.length() - 1 && DocumentNames.find(brackets.getLast().inside(body)).isEmpty()
                && DocumentPhrases.isChoice(brackets.getLast().inside(body)));
    }

    /** 쉼표·및·빗금으로 나눈다. 앞이 서류로 끝나지 않으면("개인정보 수집, 이용 동의서") 이어진 말로 본다. */
    private static List<Span> segments(String body, List<Mention> mentions) {
        Brackets brackets = new Brackets(body);
        List<Span> segments = new ArrayList<>();
        int from = 0;
        Matcher separator = SEPARATOR.matcher(body);
        while (separator.find()) {
            int start = from;
            int at = separator.start();
            if (at < start || !brackets.isOutside(separator.end() - 1) || mentions.stream().anyMatch(mention -> mention.start() <= at && at < mention.end())) {
                continue;
            }
            if (mentions.stream().anyMatch(mention -> mention.start() >= start && mention.end() <= at && brackets.isOutside(mention.start()))
                    || DocumentPhrases.looksLikeDocument(body.substring(start, at))) {
                segments.add(new Span(start, at));
                from = separator.end();
            }
        }
        if (!body.substring(from).isBlank()) {
            segments.add(new Span(from, body.length()));
        }
        return segments;
    }

    private static String cut(String body, Span span) {
        return body.substring(span.start(), span.end());
    }

    /** 서류 이름 앞의 조건. 예: "대리인 신청 시 위임장" → "대리인 신청 시" */
    private static Optional<String> leadingCondition(String segment) {
        Brackets brackets = new Brackets(segment);
        int name = DocumentNames.find(segment).stream().mapToInt(Mention::start).filter(brackets::isOutside).findFirst().orElse(-1);
        Optional<String> condition = DocumentPhrases.conditionBefore(name < 0 ? segment : segment.substring(0, name));
        return condition.filter(text -> !DocumentLabels.isPlain(text) && (name >= 0 || namesUnmatched(segment.substring(text.length()))));
    }

    /** 마스터에 없는 서류를 적은 말인지. "증빙서류"처럼 무엇인지 알 수 없는 말은 아니다. */
    private static boolean namesUnmatched(String text) {
        return DocumentPhrases.looksLikeDocument(text) && !DocumentLabels.isGeneric(text);
    }

    private void readSegment(String text, Scope scope, String source) {
        Brackets brackets = new Brackets(text);
        List<Mention> mentions = DocumentNames.find(text);
        List<Mention> outer = mentions.stream().filter(mention -> brackets.isOutside(mention.start())).toList();
        if (outer.isEmpty()) {
            readUnnamed(text, brackets, mentions, scope, source);
            return;
        }
        Scope segmentScope = scope.choice() == null && namesAlternatives(Brackets.removeFrom(text)) ? scope.plus(Scope.choice(text.strip())) : scope;
        int from = 0;
        for (int i = 0; i < outer.size(); i++) {
            Mention mention = outer.get(i);
            int to = text.length();
            if (i + 1 < outer.size()) {
                int next = outer.get(i + 1).start();
                to = brackets.outermost().stream().filter(span -> span.start() >= mention.end() && span.end() <= next).mapToInt(Span::end).max().orElse(mention.end());
            }
            to = Math.max(to, mention.end());
            readMention(text.strip(), mention, text.substring(Math.min(from, mention.start()), mention.start()), text.substring(mention.end(), to), segmentScope, source);
            from = to;
        }
    }

    private void readMention(String segment, Mention mention, String before, String after, Scope scope, String source) {
        Found item = documents.add(mention.name(), scope, source);
        if (scope.choice() == null) {
            leadingCondition(before + mention.name()).ifPresent(item::addCondition);
            if (AGENT.matcher(before).find() && !APPLICANT.matcher(before).find()) {
                item.addCondition(DocumentPhrases.withoutTrailingWords(segment)); // "대리인 신분증"
            }
        }
        if (mention.either()) {
            item.oneOf(segment);
        }
        if (DocumentPhrases.isOptional(before)) {
            item.makeOptional();
        }
        DocumentPhrases.validityIn(before).ifPresent(item::validFor);
        for (Span bracket : new Brackets(after).outermost()) {
            readDetail(bracket.inside(after), segment, item, scope, source);
        }
        String outside = DocumentPhrases.withoutCount(Brackets.removeFrom(after));
        String remark = PARTICLE.matcher(outside).replaceFirst("");
        if (scope.choice() == null && (DocumentPhrases.isConditionOnly(remark) || DocumentPhrases.isOfficialCheck(remark) || DocumentPhrases.isOptional(remark)
                || DocumentPhrases.isNotNeeded(remark) || DocumentPhrases.validityIn(remark).isPresent())) {
            readDetail(remark, segment, item, scope, source);
        }
        if (DocumentPhrases.isOpenEnded(after)) {
            item.askAgency();
        }
        if (!item.hasValidity() && DocumentNames.isPaymentHistory(mention.name())) {
            DocumentPhrases.recentMonthsIn(segment).ifPresent(item::validFor);
        }
    }

    /** 서류 뒤에 붙은 말(괄호 안이나 이름 뒤) 하나. */
    private void readDetail(String detail, String segment, Found item, Scope scope, String source) {
        if (detail.isBlank()) {
            return;
        }
        if (DocumentPhrases.isOfficialCheck(detail)) {
            item.checkedByOfficial();
            return;
        }
        if (namesOtherDocument(detail, item)) {
            if (DocumentPhrases.isNotNeeded(detail)) {
                return; // "주민등록등본(초본 불가)"
            }
            if (leadingCondition(detail).isPresent()) {
                readItems(detail, scope, source); // "주민등록등본(부모와 주소가 다를 경우 가족관계증명서)": 등본은 그대로 낸다
                return;
            }
            item.oneOf(segment); // "진단서(소견서)": 둘 중 무엇인지 모른다
            DocumentNames.find(detail).forEach(mention -> documents.add(mention.name(), scope, source).oneOf(segment));
            return;
        }
        if (!DocumentNames.find(detail).isEmpty()) {
            return; // "신분증(주민등록증, 운전면허증)"
        }
        boolean condition = DocumentPhrases.isCondition(detail);
        if (condition) {
            item.addCondition(detail);
        } else if (DocumentPhrases.isNotNeeded(detail) && DocumentPhrases.isConditionOnly(detail) && !DocumentPhrases.isOptional(detail)) {
            documents.remove(item);
        }
        if (DocumentPhrases.isOptional(detail)) {
            item.makeOptional();
        }
        DocumentPhrases.validityIn(detail).ifPresent(item::validFor);
    }

    private static boolean namesOtherDocument(String detail, Found item) {
        List<Mention> mentions = DocumentNames.find(detail);
        if (mentions.stream().anyMatch(mention -> item.isNamed(mention.name()))) {
            return false;
        }
        return !mentions.isEmpty() || (DocumentPhrases.looksLikeDocument(detail) && !QUALIFIER.matcher(detail.strip()).matches());
    }

    /** 괄호 밖에 마스터의 서류가 없는 말. */
    private void readUnnamed(String text, Brackets brackets, List<Mention> inner, Scope scope, String source) {
        String outside = Brackets.removeFrom(text).strip();
        List<String> details = brackets.outermost().stream().map(span -> span.inside(text)).toList();
        if (inner.isEmpty()) {
            if (namesUnmatched(outside) || (!outside.isEmpty() && details.stream().anyMatch(DocumentTextParser::namesUnmatched))) { // "사업계획서", "제출 서류(사업계획서 등)"
                documents.addUnmatched(lenient ? DocumentPhrases.withoutInstruction(text) : text, scope);
            } else if (lenient && namesLoosely(text)) {
                documents.addUnmatched(DocumentPhrases.withoutInstruction(text), scope);
            }
            return;
        }
        int from = documents.size();
        readBracketed(text, outside, details.stream().filter(part -> !DocumentNames.find(part).isEmpty()).collect(Collectors.joining(", ")), inner, scope, source);
        for (String detail : details) {
            if (DocumentNames.find(detail).isEmpty()) { // "거주 확인서류(등본)(행정정보공동이용 동의시 생략)"
                documents.since(from).forEach(item -> readDetail(detail, text.strip(), item, scope, source));
            }
        }
    }

    /** 서류 이름이 괄호 안에만 있는 말. */
    private void readBracketed(String text, String outside, String inside, List<Mention> inner, Scope scope, String source) {
        if (DocumentPhrases.isAlternative(outside) || DocumentPhrases.isChoice(outside)) { // "[공동이용 동의서] 또는 [주민등록등본] 중 선택"
            inner.forEach(mention -> documents.add(mention.name(), scope.plus(Scope.choice(text.strip())), source));
            return;
        }
        if (!namesUnmatched(outside) && !DocumentLabels.isCategory(outside)) {
            readItems(inside, outside.isEmpty() ? scope : scope.plus(DocumentLabels.scopeOf(outside)), source); // "방문신청(신분증 지참)"
            return;
        }
        if (inner.size() == 1 && DocumentPhrases.isNotNeeded(inside) && !DocumentPhrases.isOfficialCheck(inside)) {
            documents.addUnmatched(text, scope); // "건강보험 자격확인서(자격득실확인서 X)"
            return;
        }
        if (leadingCondition(inside).isPresent()) {
            documents.addUnmatched(outside, scope); // "사업자등록증(법인은 통장 사본)"
            readItems(inside, scope, source);
            return;
        }
        if (DocumentLabels.isCategory(outside) && isSingle(inside)) {
            readItems(inside, scope, source); // "거주 확인서류(등본)"
            return;
        }
        // "소득증빙서류(소득금액증명 등)", "토지대장(임대차계약서)": 무엇을 내야 하는지 원문으로 보여준다
        Scope choice = scope.plus(Scope.choice(text.strip()));
        inner.forEach(mention -> documents.add(mention.name(), choice, source));
        if (!DocumentLabels.isCategory(outside)) {
            documents.addUnmatched(text, scope);
        }
    }

    private static boolean isSingle(String inside) {
        List<Mention> mentions = DocumentNames.find(inside);
        return segments(inside, mentions).size() == 1 && mentions.size() == 1 && !mentions.getFirst().either() && !DocumentPhrases.isAlternative(inside)
                && !DocumentPhrases.isOpenEnded(inside.substring(mentions.getFirst().end()));
    }

    /** '또는'으로 이은 말이 서로 다른 서류인지. "부 또는 모의 통장사본"은 서류가 하나라 아니다. */
    private static boolean namesAlternatives(String outside) {
        Set<String> names = new LinkedHashSet<>();
        for (String part : DocumentPhrases.alternatives(outside)) {
            List<Mention> mentions = DocumentNames.find(part);
            if (!mentions.isEmpty()) {
                names.add(mentions.getLast().name());
            } else if (DocumentPhrases.looksLikeDocument(part)) {
                names.add(part.strip());
            }
        }
        return DocumentPhrases.isAlternative(outside) && names.size() > 1;
    }
}
