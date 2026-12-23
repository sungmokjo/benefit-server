package com.example.benefit.common.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 출력 검증 가드레일(AI-04). 게시 전에 서버에서 검사하고, 위반이 하나라도 있으면 쓰지 않는다.
 * <ul>
 *   <li>출력의 숫자·날짜·%는 원문 또는 기준값 표에 있어야 한다(숫자 정규화 후 대조).</li>
 *   <li>자격을 단정하지 않는다. '받을 수 있어요'는 '~라면'처럼 조건이 있는 문장에서만 쓴다.</li>
 *   <li>근거 인용은 원문에 실제로 있어야 한다.</li>
 * </ul>
 */
public final class AiOutputGuard {

    private static final Pattern DEFINITIVE = Pattern.compile("대상자?입니다|무조건|확정(?:적|이에요|입니다|돼요|됩니다|됐|되었)");
    /** 문장을 끝맺는 말만 본다. '받을 수 있는 금액', '받을 수 있는지'는 단정이 아니다. */
    private static final Pattern PROMISE = Pattern.compile("받(?:을|으실)\\s*수\\s*있(?:어요|습니다|답니다|네요|지요|죠|음|다(?![면고는]))");
    private static final Pattern CONDITION = Pattern.compile("[가-힣]면(?=[\\s,])|경우");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?\\n])");

    private final Set<BigDecimal> allowedNumbers = new HashSet<>();
    private final List<String> violations = new ArrayList<>();

    private AiOutputGuard(Collection<String> sourceTexts, Collection<Long> referenceNumbers) {
        sourceTexts.stream().filter(Objects::nonNull).forEach(text -> allowedNumbers.addAll(NumberTokens.allowedFrom(text)));
        referenceNumbers.stream().filter(Objects::nonNull)
                .forEach(number -> allowedNumbers.add(NumberTokens.normalize(BigDecimal.valueOf(number))));
    }

    /**
     * @param sourceTexts      정책 원문·일반화한 속성 등 출력이 근거로 삼아도 되는 글
     * @param referenceNumbers 기준값 표의 값(예: 기준중위소득 금액)
     */
    public static AiOutputGuard against(Collection<String> sourceTexts, Collection<Long> referenceNumbers) {
        return new AiOutputGuard(sourceTexts, referenceNumbers);
    }

    /** 사용자에게 보일 문장 하나를 검사한다. */
    public AiOutputGuard checkText(String label, String text) {
        if (text == null || text.isBlank()) {
            return this;
        }
        for (String sentence : SENTENCE_END.split(text)) {
            Matcher definitive = DEFINITIVE.matcher(sentence);
            Matcher promise = PROMISE.matcher(sentence);
            if (definitive.find()) {
                violations.add(label + ": 단정 표현 '" + definitive.group() + "'");
            } else if (promise.find() && !CONDITION.matcher(sentence).find()) {
                violations.add(label + ": 단정 표현 '" + promise.group() + "'");
            }
        }
        for (BigDecimal number : NumberTokens.of(text)) {
            if (!allowedNumbers.contains(number)) {
                violations.add(label + ": 원문·기준값에 없는 숫자 " + number.toPlainString());
            }
        }
        return this;
    }

    public AiOutputGuard checkTexts(String label, Collection<String> texts) {
        if (texts != null) {
            int index = 0;
            for (String text : texts) {
                checkText(label + "[" + index++ + "]", text);
            }
        }
        return this;
    }

    /** 인용 구간이 해당 원문 필드에 그대로 있는지(공백 차이는 무시). */
    public AiOutputGuard checkCitation(String label, String sourceFieldText, String citedText) {
        if (citedText == null || citedText.isBlank()) {
            violations.add(label + ": 빈 인용");
        } else if (sourceFieldText == null || !squash(sourceFieldText).contains(squash(citedText))) {
            violations.add(label + ": 원문에 없는 인용");
        }
        return this;
    }

    /** 구조 조건(개수 등) 위반을 직접 남긴다. */
    public AiOutputGuard require(boolean condition, String violation) {
        if (!condition) {
            violations.add(violation);
        }
        return this;
    }

    public boolean passed() {
        return violations.isEmpty();
    }

    public List<String> violations() {
        return List.copyOf(violations);
    }

    /** 다시 만들 때 요청 끝에 붙이는 글. 지난번에 무엇이 걸렸는지 알려 줘야 같은 문제를 되풀이하지 않는다. 위반이 없으면 빈 글. */
    public static String feedback(List<String> violations) {
        return violations.isEmpty() ? "" : "\n<rejected>\n방금 쓴 글은 아래 문제가 있어 쓰지 못했습니다. 이 문제가 없도록 처음부터 다시 쓰세요.\n- "
                + String.join("\n- ", violations) + "\n</rejected>";
    }

    private static String squash(String text) {
        return text.replaceAll("\\s+", "");
    }
}
