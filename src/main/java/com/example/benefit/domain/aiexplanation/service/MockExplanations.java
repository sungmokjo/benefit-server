package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.common.ai.AiOutputGuard;
import com.example.benefit.domain.aiexplanation.dto.CitedSpan;
import com.example.benefit.domain.aiexplanation.dto.ExampleContent;
import com.example.benefit.domain.aiexplanation.dto.SummaryContent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * AI 키가 없을 때 화면을 채우는 예시 설명(AI_PROVIDER=mock). 누구나 보는 화면이라 내용을 지어내지 않고 정책 원문의 앞부분만 옮긴다.
 * 옮기지 못한 내용이 있으면 "…"로 알리고, 원문이 없는 칸은 원문을 보라고 한다.
 */
final class MockExplanations {

    /** 한 칸에 옮기는 글의 길이. */
    static final int MAX_LENGTH = 120;

    private static final String MORE = "…";
    private static final String CAUTION = "원문의 앞부분만 옮긴 예시예요. 빠진 조건이 있을 수 있으니 신청 전에 원문을 확인해 주세요.";
    /** 줄 앞의 글머리 기호와 번호. */
    private static final Pattern BULLET = Pattern.compile("^[\\s○●□■◦ㆍ·•∙▪▶▷◇◆❍ㅇ＊*※\\-–①-⑳]+|^\\(?\\d{1,2}\\)\\s*|^[가-하]\\.\\s+");
    /** "지원대상", "신청 자격:"처럼 내용 없이 제목만 있는 줄. */
    private static final Pattern HEADING = Pattern.compile(
            "[<\\[(【]?(?:지원|신청|사업|선정|이용|서비스|교육)?\\s*(?:대상자?|내용|자격|기준|방법|기간|목적|개요)[>\\])】]?\\s*:?|.*:");

    private MockExplanations() {
    }

    static SummaryContent summary(PolicySource source) {
        Excerpt support = Excerpt.of(source, "supportContent", "amountText");
        Excerpt target = Excerpt.of(source, "target");
        Excerpt conditions = Excerpt.of(source, "selectionCriteria");
        Excerpt period = Excerpt.of(source, "applyPeriod");
        Excerpt method = Excerpt.of(source, "applyMethod");
        String apply = Stream.of(period, method).filter(found -> !found.isEmpty()).map(Excerpt::text)
                .collect(Collectors.joining(" · "));

        List<CitedSpan> spans = new ArrayList<>();
        spans.addAll(support.citedIn(1));
        spans.addAll(target.citedIn(2));
        spans.addAll(period.citedIn(3));
        spans.addAll(method.citedIn(3));
        return new SummaryContent(
                List.of(support.isEmpty() ? "지원 내용은 원문에서 확인해 주세요." : "지원 내용: " + support.text(),
                        target.isEmpty() ? "누가 대상인지는 원문에서 확인해 주세요." : "대상: " + target.text(),
                        apply.isEmpty() ? "신청 기간과 방법은 원문에서 확인해 주세요." : "신청: " + apply),
                target.text(), conditions.text(), List.of(CAUTION), spans);
    }

    /** @param basedOn 일반화한 속성("2인 가구"). 이 사람이 대상인지는 말하지 않는다 */
    static ExampleContent examples(PolicySource source, List<String> basedOn) {
        Excerpt support = Excerpt.of(source, "supportContent", "amountText");
        return new ExampleContent(
                List.of(String.join(", ", basedOn) + " 상황에 맞춘 이야기가 들어갈 자리예요. AI를 연결하면 채워져요.",
                        support.isEmpty() ? "지원 내용은 원문에서 확인해 주세요." : "원문에 적힌 지원 내용: " + support.text()),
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
            return Stream.of(fields)
                    .map(field -> of(field, source.fields()))
                    .filter(found -> !found.isEmpty())
                    .findFirst()
                    .orElse(new Excerpt(fields[0], List.of(), false));
        }

        private static Excerpt of(String field, Map<String, String> fields) {
            String original = fields.getOrDefault(field, "");
            List<String> pieces = new ArrayList<>();
            int length = 0;
            boolean more = false;
            for (String line : original.split("\\R")) {
                String text = BULLET.matcher(line).replaceFirst("").strip();
                if (text.isEmpty() || HEADING.matcher(text).matches()) {
                    continue;
                }
                String piece = pieces.isEmpty() ? cut(text) : text;
                if (length + piece.length() > MAX_LENGTH) {
                    more = true;
                    break;
                }
                more |= piece.length() < text.length();
                // 자격을 단정하는 글이나 자르다 뜻이 달라진 숫자("20 만원" → "20")는 진짜 AI 설명처럼 쓰지 않는다
                if (AiOutputGuard.against(List.of(original), List.of()).checkText(field, piece).passed()) {
                    pieces.add(piece);
                    length += piece.length() + 3;
                } else {
                    more = true;
                }
            }
            return new Excerpt(field, List.copyOf(pieces), more);
        }

        /** 너무 길면 낱말 사이에서 자른다. */
        private static String cut(String text) {
            if (text.length() <= MAX_LENGTH) {
                return text;
            }
            int space = text.lastIndexOf(' ', MAX_LENGTH);
            return text.substring(0, space > 0 ? space : MAX_LENGTH).strip();
        }

        boolean isEmpty() {
            return pieces.isEmpty();
        }

        /** 옮긴 글이 없으면 null. */
        String text() {
            return isEmpty() ? null : String.join(" · ", pieces) + (more ? MORE : "");
        }

        List<CitedSpan> citedIn(int line) {
            return pieces.stream().map(piece -> new CitedSpan(line, field, piece)).toList();
        }
    }
}
