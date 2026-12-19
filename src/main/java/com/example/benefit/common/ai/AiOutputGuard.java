package com.example.benefit.common.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * AI 출력 검증 가드레일(AI-04). 게시 전에 서버에서 검사하고, 위반이 하나라도 있으면 쓰지 않는다.
 * <ul>
 *   <li>출력의 숫자·날짜·%는 원문 또는 기준값 표에 있어야 한다(숫자 정규화 후 대조).</li>
 *   <li>단정 표현을 쓰지 않는다.</li>
 *   <li>근거 인용은 원문에 실제로 있어야 한다.</li>
 * </ul>
 */
public final class AiOutputGuard {

    public static final List<String> DEFINITIVE_PHRASES = List.of("받을 수 있습니다", "대상입니다", "확정", "무조건");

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
        for (String phrase : DEFINITIVE_PHRASES) {
            if (text.contains(phrase)) {
                violations.add(label + ": 단정 표현 '" + phrase + "'");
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

    private static String squash(String text) {
        return text.replaceAll("\\s+", "");
    }
}
