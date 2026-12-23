package com.example.benefit.domain.document.parser;

import com.example.benefit.domain.document.parser.Brackets.Span;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 서류 앞의 머리말. 예: "[선택] 장애인: 장애인증명서"의 "선택", "장애인". 머리말이 아래 서류에 주는 뜻은 {@link #scopeOf}가 정한다. */
final class DocumentLabels {

    static final int MAX_LENGTH = 60;

    private static final String BRACKETS = "([<〈《【〔（［";
    private static final Pattern DASH = Pattern.compile("^(.{1,24}?)\\s*(?:→|➔|⇒|\\s[-–—]\\s)\\s*(.+)$");
    /** 여는 괄호 없이 닫은 머리말. 예: "배우자와 주소가 다른 경우) 가족관계증명서" */
    private static final Pattern UNOPENED = Pattern.compile("^([^()]{2,40})\\)\\s*(\\S.*)$");
    /** 쉼표 뒤에도 괄호 머리말이 있으면 맨 앞의 괄호는 첫 서류에만 걸린다. 예: "(계약자) 신분증, (고인) 주민등록초본" */
    private static final Pattern NEXT_BRACKET = Pattern.compile("[,/]\\s*\\([^)]{1,30}\\)\\s*[가-힣]");

    /** 어떤 서류인지 알려 주지 않는 말. 예: "신청인 제출서류", "공통 구비서류" */
    private static final String GENERIC = "[\\s()\\[\\]<>·ㆍ,/&:.+*~\\d]|신청인|신청자|민원인|본인|지원자|지원금|지원|대상자별|대상자|대상|참여자|참가자|청구인|청구|계약자|고인|학생|보호자|배우자|산모|아동|대표자|전원|모두|각각"
            + "|제출해야|준비해야|제출용|미제출|제출|구비|필요\\s*서류|필요한|필수|공통|공동|기본|증빙|증명|증거|신청|접수|준비|첨부|지참|관련|안내|사항|서류|자료|목록|내용|확인|입증|아래|다음|모든|전체|서식|양식|별지|별첨|붙임"
            + "|제\\s*\\d+\\s*호|단계|하는|하여야|할|또는|시|후|전|때|및|의|등|각|이|가|은|는|을|를|와|과|용|별|부|모|종|것|물|들|방법|절차|구분|유형|호|총|개";
    private static final Pattern GENERIC_ONLY = Pattern.compile("(?:" + GENERIC + ")*+");
    /** 누구나 내는 서류 앞에 붙는 머리말. 조건이 아니다. 예: "공통서류", "본인 신청 시", "연령" */
    private static final Pattern PLAIN = Pattern.compile("(?:부모|자녀|직계가족|가족|세대주|세대원|가구원|개인정보|기타|연령|소득|거주지|거주|주소|신분|자격|재산|" + GENERIC + ")*+");
    /** 서류의 쓰임을 적은 머리말. 예: "거주사실 증빙서류", "가구원 확인", "월세지급을 위한" */
    private static final Pattern CATEGORY = Pattern.compile("(?:서류|자료|증빙|증명|입증|확인|정보|여부|사항|현황|사실|위한|위하여|용)(?:\\s*등)?$");
    /** 제출 방법을 적은 머리말. 예: "발급 후 업로드", "자세한 사항은 공고문 참고" */
    private static final Pattern INSTRUCTION = Pattern.compile("으므로|바랍|바람|반드시|문의|참고|참조|업로드|다운로드|유의|주의|중요|^(?:온라인|이메일|우편|방문|파일|현장)\\s*(?:제출|작성)$");
    /** 서류가 아니라 안내를 적은 머리말 */
    private static final Pattern INFORMATION = Pattern.compile("^(?:발급처|발급\\s*방법|발급\\s*안내|제출처|접\\s*수\\s*처|신청처|문의처?|신청\\s*방법|접수\\s*방법|제출\\s*방법|파일명|기간|신청\\s*기간|조회\\s*기간|분량|비고|유의\\s*사항|주의\\s*사항?"
            + "|참고(?:\\s*사항)?|안내(?:\\s*사항)?|출력\\s*방법|유효\\s*기간|발급\\s*기준|세목|지원\\s*내용|지원\\s*대상|신청\\s*자격)$");
    /** 주소나, 항목 번호를 가리키는 안내("①~⑥은 필수 제출") */
    private static final Pattern NOT_LABEL = Pattern.compile("://|[①-⑳]\\s*[~은는]");
    private static final Pattern EXAMPLE = Pattern.compile("^예\\s*(?:시|[)])?$");
    /** '공    통'처럼 한 글자씩 띄어 쓴 말 */
    private static final Pattern SPACED = Pattern.compile("(?<=(?:^|\\s)[가-힣])\\s+(?=[가-힣](?:\\s|$))");

    /** 줄 앞의 머리말들과 나머지. 나머지가 비면 줄 전체가 머리말이다. */
    record Labeled(List<String> labels, String rest) {
    }

    private DocumentLabels() {
    }

    static Labeled split(String body) {
        List<String> labels = new ArrayList<>();
        String rest = body;
        for (Labeled next = first(rest); next != null; next = rest.isEmpty() ? null : first(rest)) {
            labels.addAll(next.labels());
            rest = next.rest();
        }
        return new Labeled(labels, rest);
    }

    /** 맨 앞의 머리말 하나와 나머지. 머리말이 없으면 null. */
    private static Labeled first(String body) {
        if (body.isEmpty()) {
            return null;
        }
        Brackets brackets = new Brackets(body);
        if (BRACKETS.indexOf(body.charAt(0)) >= 0 && !brackets.outermost().isEmpty() && brackets.outermost().getFirst().start() == 0) {
            return bracketed(body, brackets.outermost().getFirst());
        }
        int colon = colonOf(body, brackets);
        if (colon > 0) {
            return beforeColon(body.substring(0, colon).strip(), withoutColon(body.substring(colon)));
        }
        Matcher unopened = UNOPENED.matcher(body);
        if (unopened.find() && !namesDocument(unopened.group(1))) {
            return new Labeled(List.of(unopened.group(1).strip()), unopened.group(2));
        }
        Matcher dash = DASH.matcher(body);
        if (dash.find() && !namesDocument(dash.group(1)) && namesDocument(dash.group(2))) {
            return new Labeled(List.of(dash.group(1).strip()), dash.group(2).strip());
        }
        return null;
    }

    private static Labeled bracketed(String body, Span span) {
        String inside = span.inside(body);
        String rest = withoutColon(body.substring(span.end()));
        if (inside.isEmpty()) {
            return new Labeled(List.of(), rest);
        }
        if (namesDocument(inside) && !DocumentPhrases.isConditionOnly(inside)) { // "(계약서 명의자가 부모님일 경우) 가족관계증명서"는 머리말
            return rest.isEmpty() ? new Labeled(List.of(), inside) : null;
        }
        return body.charAt(0) == '(' && NEXT_BRACKET.matcher(rest).find() ? null : new Labeled(List.of(inside), rest);
    }

    /** ':' 앞이 서류면 뒤는 그 서류의 설명이다. 예: "신분증 : 주민등록증, 운전면허증" */
    private static Labeled beforeColon(String label, String rest) {
        if (!namesDocument(label)) {
            return new Labeled(List.of(label), rest);
        }
        boolean detail = !DocumentNames.find(label).isEmpty() || namesDocument(rest) || DocumentPhrases.hasCondition(rest);
        return new Labeled(List.of(), rest.isEmpty() || !detail ? label : label + " (" + rest.replace('(', '[').replace(')', ']') + ")");
    }

    private static String withoutColon(String text) {
        return text.replaceFirst("^\\s*(?:[:：]|[-–—]\\s)\\s*", "").strip();
    }

    /** 머리말을 끝내는 ':'의 자리. 주소(https:)와 시각(09:00)은 뺀다. 없으면 -1. */
    private static int colonOf(String body, Brackets brackets) {
        for (int i = 1; i < body.length() && i <= MAX_LENGTH; i++) {
            char c = body.charAt(i);
            if ((c == ':' || c == '：') && brackets.isOutside(i)) {
                boolean time = i + 1 < body.length() && Character.isDigit(body.charAt(i - 1)) && Character.isDigit(body.charAt(i + 1));
                return time || body.startsWith("//", i + 1) ? -1 : i;
            }
        }
        return -1;
    }

    /** 특정한 서류를 적은 말인지. "제출서류", "소득 증빙서류" 같은 묶음 이름은 아니다. */
    static boolean namesDocument(String text) {
        return !DocumentNames.find(Brackets.removeFrom(text)).isEmpty()
                || (DocumentPhrases.looksLikeDocument(text) && !isPlain(text) && !isCategory(text));
    }

    /** 아래 줄의 머리말이 아니라 항목 번호를 가리키는 안내나 주소인지. */
    static boolean isNotLabel(String text) {
        return NOT_LABEL.matcher(text).find() && !DocumentPhrases.isChoice(text);
    }

    /** 서류를 묶는 이름일 뿐이라 서류로 보여줄 것이 없는 말인지. "소득 증빙서류", "기타 서류"는 무엇을 낼지 물어보게 보여준다. */
    static boolean isGeneric(String text) {
        return GENERIC_ONLY.matcher(normalized(text)).matches();
    }

    static boolean isPlain(String label) {
        return PLAIN.matcher(normalized(label)).matches() && !DocumentPhrases.hasCondition(label);
    }

    static boolean isCategory(String label) {
        return CATEGORY.matcher(DocumentPhrases.withoutTrailingWords(Brackets.removeFrom(label))).find();
    }

    private static String normalized(String label) {
        return SPACED.matcher(label).replaceAll("").replaceAll("^[<〈《【〔［\\s]+|[>〉》】〕］*\\-–—\\s]+$", "").strip();
    }

    static Scope scopeOf(String label) {
        String text = normalized(label);
        if (DocumentPhrases.isOfficialCheck(text)) {
            return Scope.OFFICIAL;
        }
        if (INFORMATION.matcher(text).find()) {
            return Scope.NOTE;
        }
        String validity = DocumentPhrases.validityIn(text).orElse(null);
        boolean optional = DocumentPhrases.isOptional(text);
        boolean choice = DocumentPhrases.isChoice(text) || EXAMPLE.matcher(text).find();
        boolean conditional = !isPlain(text) && !DocumentPhrases.isSentence(text) && !isNotLabel(text) && (DocumentPhrases.hasCondition(text) || DocumentPhrases.namesGroup(text)
                || !(optional || choice || validity != null || isCategory(text) || INSTRUCTION.matcher(text).find()));
        return new Scope(false, false, optional, choice ? text : null, conditional ? List.of(text) : List.of(), validity);
    }
}
