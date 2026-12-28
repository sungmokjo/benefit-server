package com.example.benefit.domain.document.parser;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 원문에 적힌 첨부파일 이름. 복지로는 구비서류 자리에 서류 대신 첨부파일 이름만 준다.
 * 신청서·동의서처럼 신청인이 써서 내는 서식만 서류로 보고, 지침·조례·안내문과 기관이 쓰는 사업계획서·통지서는 뺀다.
 */
final class AttachedForms {

    private static final Pattern FILE_NAME = Pattern.compile("(?i)\\s*\\.(?:hwpx?|pdf|docx?|xlsx?|pptx?|zip|jpe?g|png)\\s*[)\\]]?$");
    /** 서식 번호. 예: "[별지 제1호서식]", "별지2 ", "붙임 1. ", "(서식1-2호)", "(최종)" */
    private static final Pattern FORM_NUMBER = Pattern.compile("^(?:[(\\[](?:별지|서식|양식|붙임|최종|제\\s*\\d+\\s*호)[^)\\]]*[)\\]]|(?:별지|별첨|붙임|서식)\\s*(?:제?\\s*\\d+\\s*호?(?:\\s*서식)?)?[\\s._]+)\\s*");
    /** 이름 뒤에 붙은 말. 예: "(서식)", " (3)", "(2023.01.06.)", "(장애인복지법 시행규칙)", "-개정", " 2023" */
    private static final Pattern VERSION = Pattern.compile("\\s*\\((?:서식|양식|최종|(?:개정)?[\\d.\\s]+년?|[^()]*(?:고시|조례|규칙|규정|법))\\)$|\\s*-\\s*개정$|\\s+20\\d{2}년?\\s*(?=\\([^()]*\\)$|$)");
    private static final Pattern FILLED_BY_APPLICANT = Pattern.compile("(?:신청서|신고서|청구서|동의서|서약서|의뢰서|위임장|위임서|(?:신청|청구)\\s*(?=서식|양식))(?:\\s*(?:서식|양식))?(?:\\s*\\d+\\s*부|\\s*등\\s*\\d+\\s*종)?$");
    private static final Pattern NOTICE = Pattern.compile("공고문|안내문");

    private AttachedForms() {
    }

    /** "챌린지 과제 계획서(8페이지 이내.pptx)"처럼 서류 이름 뒤 괄호에 파일 종류를 적은 말은 파일 이름이 아니다. */
    static boolean isFileName(String text) {
        Matcher extension = FILE_NAME.matcher(text);
        return extension.find() && (new Brackets(text).isOutside(extension.start()) || !DocumentPhrases.looksLikeDocument(text));
    }

    /** 첨부파일 이름만 있는 원문에서 신청인이 쓰는 서식들의 이름. 다른 말도 있는 원문이면 빈 목록. */
    static List<String> namesIn(String text) {
        List<String> rows = text == null ? List.of() : text.lines().map(String::strip).filter(row -> !row.isEmpty()).toList();
        return rows.stream().allMatch(AttachedForms::isFileName) ? rows.stream().map(AttachedForms::nameOf).flatMap(Optional::stream).distinct().toList() : List.of();
    }

    /** 서식의 종류. 예: "효도수당 지급 신청서" → "신청서" */
    static String kindOf(String name) {
        Matcher kind = FILLED_BY_APPLICANT.matcher(Brackets.removeFrom(name).strip());
        return kind.find() ? kind.group() : name;
    }

    /** 서류 이름들에 없는 서식. "신청서"라고만 적은 이름은 신청서 서식이 하나일 때만 그 서식으로 본다. */
    static List<String> missingFrom(List<String> names, List<String> forms) {
        return forms.stream().filter(form -> {
            boolean onlyOne = forms.stream().filter(other -> kindOf(other).equals(kindOf(form))).count() == 1;
            return names.stream().noneMatch(name -> isSame(form, name, onlyOne));
        }).toList();
    }

    /** 종류가 같고, 한쪽에 적은 말이 다른 쪽에 다 있으면 같은 서식이다. 예: "효도수당 지급 신청서"와 "효도수당 신청서" */
    private static boolean isSame(String form, String name, boolean onlyOne) {
        String formName = Brackets.removeFrom(form).strip();
        String other = Brackets.removeFrom(name).strip();
        if (!squash(other).endsWith(squash(kindOf(form)))) {
            return false;
        }
        return squash(other).equals(squash(kindOf(form))) ? onlyOne : hasWordsOf(formName, other) || hasWordsOf(other, formName);
    }

    /** 긴 이름은 다섯 낱말에 하나쯤 달라도 같은 말로 본다. 예: "국제결혼가정 자녀 입학 지원금 지원 신청서"와 "국제결혼자녀입학 지원금 지원신청서" */
    private static boolean hasWordsOf(String text, String words) {
        String squashed = squash(text);
        List<String> each = List.of(words.split("\\s+"));
        return each.stream().filter(word -> !squashed.contains(word)).count() <= each.size() / 5;
    }

    private static String squash(String text) {
        return text.replaceAll("\\s+", "");
    }

    /** 신청인이 쓰는 서식이면 서식 번호와 확장자를 뗀 이름. */
    static Optional<String> nameOf(String fileName) {
        String name = FILE_NAME.matcher(fileName).replaceFirst("");
        name = FORM_NUMBER.matcher(name.replaceFirst("^[★☆\\s]+", "")).replaceFirst("");
        for (String shorter = VERSION.matcher(name).replaceFirst(""); !shorter.equals(name); shorter = VERSION.matcher(name).replaceFirst("")) {
            name = shorter;
        }
        return FILLED_BY_APPLICANT.matcher(Brackets.removeFrom(name).strip()).find() && !NOTICE.matcher(name).find() ? Optional.of(name.strip()) : Optional.empty();
    }
}
