package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.common.ai.AiOutputGuard;
import com.example.benefit.domain.aiexplanation.dto.CitedSpan;
import com.example.benefit.domain.aiexplanation.dto.ExampleContent;
import com.example.benefit.domain.aiexplanation.dto.SummaryContent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * AI 키가 없을 때 AI 칸을 채우는 글(AI_PROVIDER=mock). 화면에는 AI 설명과 같은 이름으로 나온다.
 * 누구나 보고 믿는 화면이라 내용을 지어내지 않고 정책 원문의 앞부분만 옮긴다. 옮기지 못한 내용이 있으면 "…"로 알리고,
 * 원문이 없는 칸은 원문을 보라고 한다.
 */
final class MockExplanations {

    /** 한 칸에 옮기는 글의 길이. 문장 중간에서는 자르지 않으므로 첫 문장이 길면 이보다 길 수 있다. */
    static final int MAX_LENGTH = 120;
    /** 요약의 대상 줄에 옮기는 글의 길이. 자세한 대상은 아래 칸에 따로 나온다. */
    private static final int SUMMARY_TARGET_LENGTH = 60;

    private static final String MORE = "…";
    private static final String SEPARATOR = " · ";
    private static final String CAUTION = "여기에 없는 조건이 있을 수 있으니 신청 전에 원문을 확인해 주세요.";
    /** 줄 앞의 글머리 기호와 번호. */
    private static final Pattern BULLET = Pattern.compile("^[\\s\\p{So}\\p{Co}\\p{Cf}ㆍ·•∙‣․‧⦁∘･▷ㅇ＊*※\\-–→①-⑳]+|^\\(?\\d{1,2}\\)\\s*|^[가-하]\\.\\s+");
    /** 한 줄에 이어 쓴 글을 잘라도 되는 곳: 문장이 끝난 뒤나 새 항목 앞. "읍.면.동"의 점은 문장 끝이 아니다. */
    private static final Pattern SENTENCE_END = Pattern.compile(
            "(?<=[가-힣][다요음함됨임]\\.)|(?=[※○●□■▶❍◦①-⑳])|(?<=\\s)(?=[-*ㆍ·]\\s?\\S|\\d{1,2}\\)|\\d{1,2}\\.\\s)");
    /** "지원대상", "제외대상:"처럼 내용 없이 제목만 있는 줄. */
    private static final Pattern HEADING = Pattern.compile(heading("대상자?|내용|자격|기준|방법|기간|목적|개요") + "|.*:");
    /** 칸마다 처음에 나오면 빼도 되는 제목. 화면의 제목과 같은 말이다. 다른 제목을 빼면 제외 대상이 지원 대상처럼 읽힌다. */
    private static final Map<String, Pattern> OWN_HEADINGS = Map.of(
            "supportContent", Pattern.compile("^" + heading("내용|개요|목적")),
            "amountText", Pattern.compile("^" + heading("내용")),
            "target", Pattern.compile("^" + heading("대상자?|자격")),
            "selectionCriteria", Pattern.compile("^" + heading("기준|자격|대상자?")),
            "applyPeriod", Pattern.compile("^" + heading("기간")),
            "applyMethod", Pattern.compile("^" + heading("방법")));

    private MockExplanations() {
    }

    /** 괄호나 쌍점으로 끝나거나 그 말만 있는 제목. "대상자 모집"처럼 이어지는 글은 제목이 아니다. */
    private static String heading(String words) {
        return "[<\\[(【]?(?:지원|신청|사업|선정|이용|서비스|교육)?\\s*(?:" + words + ")(?:[>\\])】]\\s*:?|\\s*:|$)\\s*";
    }

    static SummaryContent summary(PolicySource source) {
        Excerpt support = Excerpt.of(source, "supportContent", "amountText");
        Excerpt target = Excerpt.of(source, SUMMARY_TARGET_LENGTH, "target");
        Excerpt conditions = Excerpt.of(source, "selectionCriteria");
        Excerpt period = Excerpt.of(source, "applyPeriod");
        Excerpt method = Excerpt.of(source, "applyMethod");
        String apply = Stream.of(period, method).filter(found -> !found.isEmpty()).map(Excerpt::text)
                .collect(Collectors.joining(SEPARATOR));

        List<CitedSpan> spans = new ArrayList<>();
        spans.addAll(support.citedIn(1));
        spans.addAll(target.citedIn(2));
        spans.addAll(period.citedIn(3));
        spans.addAll(method.citedIn(3));
        return new SummaryContent(
                List.of(support.isEmpty() ? "지원 내용은 원문에서 확인해 주세요." : "지원 내용: " + support.text(),
                        target.isEmpty() ? "누가 대상인지는 원문에서 확인해 주세요." : "대상: " + target.text(),
                        apply.isEmpty() ? "신청 기간과 방법은 원문에서 확인해 주세요." : "신청: " + apply),
                Excerpt.of(source, "target").text(), conditions.text(), List.of(CAUTION), spans);
    }

    /** @param basedOn 일반화한 속성("2인 가구"). 이 사람이 대상인지는 말하지 않는다 */
    static ExampleContent examples(PolicySource source, List<String> basedOn) {
        Excerpt target = Excerpt.of(source, "target");
        Excerpt support = Excerpt.of(source, "supportContent", "amountText");
        String person = String.join(", ", basedOn);
        return new ExampleContent(
                List.of(target.isEmpty() ? person + "라면 누가 대상인지 원문에서 먼저 확인해 보세요."
                                : person + "라면 이 조건에 맞는지 먼저 확인해 보세요. " + target.text(),
                        support.isEmpty() ? "지원 내용은 원문에서 확인해 주세요." : "지원 내용은 이래요. " + support.text()),
                List.of(CAUTION));
    }

    /**
     * 원문 한 칸에서 옮긴 글.
     *
     * @param pieces 원문에 그대로 있는 구간들
     * @param more   옮기지 못한 내용이 있는지
     */
    private record Excerpt(String field, List<String> pieces, boolean more) {

        /** 앞에 적은 칸부터 보고, 옮길 글이 있는 첫 칸을 쓴다. */
        static Excerpt of(PolicySource source, String... fields) {
            return of(source, MAX_LENGTH, fields);
        }

        static Excerpt of(PolicySource source, int maxLength, String... fields) {
            return Stream.of(fields)
                    .map(field -> of(field, source.fields().getOrDefault(field, ""), maxLength))
                    .filter(found -> !found.isEmpty())
                    .findFirst()
                    .orElse(new Excerpt(fields[0], List.of(), false));
        }

        private static Excerpt of(String field, String original, int maxLength) {
            List<String> pieces = new ArrayList<>();
            int length = 0;
            boolean more = false;
            for (String line : original.split("\\R")) {
                String text = BULLET.matcher(line).replaceFirst("").strip();
                if (pieces.isEmpty()) {
                    text = OWN_HEADINGS.get(field).matcher(text).replaceFirst("");
                }
                if (text.isEmpty()) {
                    continue;
                }
                String piece = pieces.isEmpty() ? cut(text, maxLength) : text;
                if (!pieces.isEmpty() && length + piece.length() > maxLength) {
                    more = true;
                    break;
                }
                // 자격을 단정하는 글은 쓰지 않는다. 건너뛰면 앞뒤 뜻이 달라질 수 있어 거기서 멈춘다
                if (!AiOutputGuard.against(List.of(original), List.of()).checkText(field, piece).passed()) {
                    more = true;
                    break;
                }
                pieces.add(piece);
                length += piece.length() + SEPARATOR.length();
                if (piece.length() < text.length()) {
                    more = true;
                    break;
                }
            }
            while (more && pieces.size() > 1 && HEADING.matcher(pieces.getLast()).matches()) {
                pieces.removeLast(); // 뒤의 글을 싣지 못해 제목만 남았다
            }
            return new Excerpt(field, List.copyOf(pieces), more);
        }

        /** 너무 길면 문장이 끝나는 곳에서 자른다. 문장 중간에서 자르면 "~는 제외" 같은 끝말이 빠져 뜻이 뒤집힐 수 있다. */
        private static String cut(String text, int maxLength) {
            if (text.length() <= maxLength) {
                return text;
            }
            int end = 0;
            Matcher ends = SENTENCE_END.matcher(text);
            while (ends.find() && (end == 0 || ends.start() <= maxLength)) {
                if (ends.start() >= maxLength / 4) { // 너무 앞이면 "지원대상" 같은 제목만 남는다
                    end = ends.start();
                }
            }
            return end == 0 ? text : text.substring(0, end).strip();
        }

        boolean isEmpty() {
            return pieces.isEmpty();
        }

        /** 옮긴 글이 없으면 null. 제목 뒤에는 쌍점을 붙여 다음 글과 잇는다. */
        String text() {
            if (isEmpty()) {
                return null;
            }
            StringBuilder text = new StringBuilder(pieces.getFirst());
            for (int i = 1; i < pieces.size(); i++) {
                String before = pieces.get(i - 1);
                boolean afterHeading = HEADING.matcher(before).matches();
                text.append(!afterHeading ? SEPARATOR : before.endsWith(":") ? " " : ": ").append(pieces.get(i));
            }
            return text.append(more ? MORE : "").toString();
        }

        List<CitedSpan> citedIn(int line) {
            return pieces.stream().map(piece -> new CitedSpan(line, field, piece)).toList();
        }
    }
}
