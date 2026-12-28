package com.example.benefit.domain.document.parser;

import java.util.regex.Pattern;
import java.util.stream.Stream;

/** 신청 방법 글에서 서류 앞에 적은 말이 일부 사람만, 또는 어떤 때에만 내라는 조건인지 알아본다. */
final class ApplyTextConditions {

    static final int MAX_LENGTH = 40;

    private static final Pattern PROXY = Pattern.compile("대리(?!점)|위임(?!장)");
    /** 대리로도 된다는 안내. 조건이 아니다. 예: "대리 신청 가능" */
    private static final Pattern PERMISSION = Pattern.compile("(?:가능|불가)(?!\\s*시|능|한)");
    /** 본인이 신청할 때의 말. "본인 외", "본인이 아닌 경우", "본인 방문이 어려워"는 아니다. */
    private static final Pattern SELF = Pattern.compile("본인(?!\\s*(?:외(?![가-힣])|이?\\s*아닌|이?\\s*(?:직접\\s*)?(?:방문|신청|접수)\\s*(?:이|을|를)?\\s*(?:어려|불가|못|곤란|힘)))");
    /** 언제인지 적은 말. 예: "사망위로금 신청 시" */
    private static final Pattern WHEN = Pattern.compile("[가-힣]\\s*시$");
    /** 누가, 어떻게 신청할 때인지 알려 주는 말. 나머지 '신청 시'는 그 정책의 신청 전체를 뜻할 때가 많다. */
    private static final Pattern WHO_OR_HOW = Pattern.compile("(?:미성년자?|외국인|가족|유족|단체|법인|온라인|인터넷|방문|우편|팩스|보호자|배우자)\\s*(?:신청|접수|방문|수령|제출|청구)\\s*시$|(?:필요|해당)\\s*시$");
    private static final Pattern AND = Pattern.compile("\\s*(?:및|또는|[,/·ㆍ])\\s*");
    private static final Pattern APPLYING = Pattern.compile("[가-힣]\\s*(?:신청|청구|접수)\\s*시$");

    private ApplyTextConditions() {
    }

    /** 대리로 신청할 때만의 말인지. "본인 또는 대리인"은 누구나다. */
    static boolean isProxy(String text) {
        return namesProxy(Brackets.removeFrom(text)) && !SELF.matcher(text).find() && !PERMISSION.matcher(text).find() && !ApplyTextDocuments.namesDocument(text);
    }

    static boolean namesProxy(String text) {
        return PROXY.matcher(text).find();
    }

    /** 말 전체가 조건이면 그 말, 아니면 빈 글. 예: "대리 신청 시", "미성년자의 경우", "외국인" */
    static String of(String text) {
        if (text.isEmpty() || text.length() > MAX_LENGTH || SELF.matcher(text).find() || ApplyTextDocuments.namesDocument(text)) {
            return "";
        }
        boolean condition = isProxy(text) || (WHEN.matcher(text).find() ? WHO_OR_HOW.matcher(text).find()
                : AND.splitAsStream(text).allMatch(DocumentPhrases::isConditionOnly) || DocumentPhrases.conditionBefore(text).filter(text::equals).isPresent());
        return condition ? text : "";
    }

    /** 어떤 신청 때인지 적은 말. 예: "(원본 지참) 사망위로금 신청 시" → "사망위로금 신청 시". 누구나 하는 신청("신청 시")이거나 없으면 빈 글 */
    static String occasionOf(String lead) {
        String occasion = WHEN.matcher(lead).find() ? lead.substring(lead.lastIndexOf(')') + 1).strip() : "";
        return occasion.isEmpty() || DocumentLabels.isPlain(occasion) ? "" : occasion;
    }

    /** 원천이 줄바꿈을 없애 앞 목록의 마지막 서류가 붙었으면 뗀다. 예: "통장사본 대리신청 시" → "대리신청 시" */
    static String withoutGluedDocument(String lead) {
        return Stream.iterate(lead.length() - 1, at -> at > 1, at -> at - 1)
                .filter(at -> DocumentPhrases.looksLikeDocument(lead.substring(0, at)))
                .map(at -> lead.substring(at).strip())
                .filter(rest -> isProxy(rest) || APPLYING.matcher(rest).find())
                .findFirst().orElse(lead);
    }
}
