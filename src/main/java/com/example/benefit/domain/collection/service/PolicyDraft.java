package com.example.benefit.domain.collection.service;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.policy.entity.AmountCycle;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import lombok.Builder;

/**
 * 원천 응답 하나를 policies 열에 맞춘 정규화본(DAT-01 처리 로직 3).
 * 열 길이를 넘는 글은 잘라 끝에 '…'를 붙이고, 길이를 넘는 링크는 버린다(잘린 링크는 열리지 않으니까).
 * 분야(category)와 금액(amount*)은 원문에서 뽑는 값이라, 어댑터가 비워 두면 수집 실행이 withDerivedFields로 채운다.
 *
 * @param supportConditions 정부24 지원조건(JA 코드 → 'Y' 또는 나이). 지원조건이 없는 원천이면 null이고, 그러면 지원조건 행을 건드리지 않는다
 * @param regionCode        대상 지역(policies.region_code, PolicyRegions). null이면 전국(알 수 없을 때도), 2자리면 시·도 전역, 5자리면 그 시·군·구
 * @param regionCodes       regionCode 하나로 다 적을 수 없는 대상 지역 전체(policies.region_codes). regionCode로 충분하면 null
 */
@Builder(toBuilder = true)
public record PolicyDraft(
        String name,
        String organization,
        PolicyType policyType,
        String sourceCategory,
        Category category,
        LocalDateTime applyStartAt,
        LocalDateTime applyEndAt,
        boolean applyAlwaysOpen,
        String applyPeriodText,
        String applyPlaceText,
        String applyMethodText,
        String applyUrl,
        String sourceUrl,
        String targetText,
        String selectionCriteria,
        String supportContent,
        String amountText,
        Long amountValue,
        AmountCycle amountCycle,
        boolean amountExact,
        String supportPeriodText,
        String contactText,
        String lawBasis,
        String documentsText,
        LocalDateTime sourceModifiedAt,
        Map<String, String> supportConditions,
        String regionCode,
        String regionCodes
) {
    /** TEXT 열(65,535바이트)에 4바이트 글자만 와도 들어가는 길이 */
    static final int TEXT_LIMIT = 16_000;

    public PolicyDraft {
        name = cut(name, 300);
        organization = cut(organization, 200);
        sourceCategory = cut(sourceCategory, 300);
        applyPeriodText = cut(applyPeriodText, 500);
        applyPlaceText = cut(applyPlaceText, 500);
        applyMethodText = cut(applyMethodText, TEXT_LIMIT);
        applyUrl = link(applyUrl);
        sourceUrl = link(sourceUrl);
        targetText = cut(targetText, TEXT_LIMIT);
        selectionCriteria = cut(selectionCriteria, TEXT_LIMIT);
        supportContent = cut(supportContent, TEXT_LIMIT);
        amountText = cut(amountText, 300);
        supportPeriodText = cut(supportPeriodText, 300);
        contactText = cut(contactText, 500);
        lawBasis = cut(lawBasis, 1000);
        documentsText = cut(documentsText, TEXT_LIMIT);
        supportConditions = supportConditions == null ? null : Collections.unmodifiableMap(new TreeMap<>(supportConditions));
        if (applyAlwaysOpen) {
            applyStartAt = null;
            applyEndAt = null;
        }
    }

    /**
     * 어댑터가 정하지 않은 분야·금액을 원천 분야 원문·정책명·지원 내용에서 뽑아 채운다(PolicyCategories, PolicyAmounts).
     * 어댑터가 정한 값은 그대로 둔다.
     */
    public PolicyDraft withDerivedFields() {
        PolicyDraftBuilder builder = toBuilder();
        if (category == null) {
            builder.category(PolicyCategories.classify(sourceCategory, name));
        }
        if (amountText == null && amountValue == null) {
            PolicyAmounts.Amount amount = PolicyAmounts.find(supportContent);
            if (amount != null) {
                builder.amountText(amount.text())
                        .amountValue(amount.value())
                        .amountCycle(amount.cycle())
                        .amountExact(amount.exact());
            }
        }
        return builder.build();
    }

    /** 대상 지역(PolicyRegions)을 두 칸에 나눠 담는다. */
    public static class PolicyDraftBuilder {
        public PolicyDraftBuilder region(PolicyRegions.Target target) {
            return regionCode(target.code()).regionCodes(target.codes());
        }
    }

    static String cut(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        int end = max - 1;
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end) + "…";
    }

    private static String link(String url) {
        return url == null || url.length() > 1000 ? null : url;
    }
}
