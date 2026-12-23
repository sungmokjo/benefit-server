package com.example.benefit.domain.collection.service;

import static com.example.benefit.common.enums.Category.ASSET;
import static com.example.benefit.common.enums.Category.EMPLOYMENT;
import static com.example.benefit.common.enums.Category.FAMILY;
import static com.example.benefit.common.enums.Category.HEALTH;
import static com.example.benefit.common.enums.Category.HOUSING;
import static com.example.benefit.common.enums.Category.LIVING;
import static com.example.benefit.common.enums.Category.SCHOLARSHIP_EDU;

import com.example.benefit.common.enums.Category;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 원천 분야 원문과 정책명으로 정책 분야(Category, 명세 5장) 하나를 정한다(DAT-01 정규화).
 * <ol>
 *   <li>정책명에 장학·학자금·등록금이 있으면 장학금·학자금·교육비, 저축·적금·자산형성·통장·도약계좌가 있으면 자산 형성·금융.</li>
 *   <li>원천 분야 원문(정부24 서비스분야, 복지로 관심주제, 온통청년 대·중분류, 한국장학재단 상품구분)을 쉼표·'>' 등으로 나눈
 *       낱말마다 분야를 찾는다. 원천 분야가 없거나 맞는 분야가 없으면 정책명에서 찾는다.</li>
 *   <li>정부24 '보육·교육'처럼 교육과 육아가 같이 나오면, 정책명에 보육·아동 같은 말이 있을 때만 결혼·출산·육아로 본다.</li>
 *   <li>여러 분야가 나오면 더 좁은 분야를 고른다:
 *       장학금·학자금·교육비 &gt; 주거 &gt; 자산 형성·금융 &gt; 취업·구직 &gt; 결혼·출산·육아 &gt; 건강·의료 &gt; 생활 안정.</li>
 * </ol>
 * 맞는 분야가 없으면(정부24 '행정·안전', 온통청년 '참여권리' 등) null.
 */
public final class PolicyCategories {
    private static final Pattern SCHOLARSHIP_NAME = Pattern.compile("장학|학자금|등록금");
    private static final Pattern ASSET_NAME = Pattern.compile("저축|적금|자산\\s?형성|통장|도약계좌");
    private static final Pattern CHILDCARE_NAME = Pattern.compile("보육|어린이집|유치원|영유아|아동|육아|양육|아이");
    private static final Pattern SEPARATORS = Pattern.compile("[,;|/>\\n]");

    /** 분야를 고르는 순서(좁은 분야 먼저) */
    private static final List<Category> PRIORITY = List.of(SCHOLARSHIP_EDU, HOUSING, ASSET, EMPLOYMENT, FAMILY, HEALTH, LIVING);

    private static final Map<Category, Pattern> WORDS = new EnumMap<>(Map.of(
            SCHOLARSHIP_EDU, Pattern.compile("교육|장학|학자금|등록금"),
            HOUSING, Pattern.compile("주거|주택|전월세|전세|월세|임대"),
            ASSET, Pattern.compile("금융|자산|저축"),
            EMPLOYMENT, Pattern.compile("일자리|고용|취업|구직|창업|재직|직업"),
            FAMILY, Pattern.compile("임신|출산|보육|육아|양육|입양|결혼|아동"),
            HEALTH, Pattern.compile("건강|의료|보건|질환|질병"),
            LIVING, Pattern.compile("생활|복지|돌봄|문화|에너지|위기")));

    private PolicyCategories() {
    }

    public static Category classify(String sourceCategory, String name) {
        String policyName = name == null ? "" : name;
        if (SCHOLARSHIP_NAME.matcher(policyName).find()) {
            return SCHOLARSHIP_EDU;
        }
        if (ASSET_NAME.matcher(policyName).find()) {
            return ASSET;
        }
        Set<Category> found = EnumSet.noneOf(Category.class);
        if (sourceCategory != null) {
            for (String word : SEPARATORS.split(sourceCategory)) {
                found.addAll(matches(word));
            }
        }
        if (found.isEmpty()) {
            found.addAll(matches(policyName));
        }
        if (found.contains(SCHOLARSHIP_EDU) && found.contains(FAMILY)) {
            found.remove(CHILDCARE_NAME.matcher(policyName).find() ? SCHOLARSHIP_EDU : FAMILY);
        }
        return PRIORITY.stream().filter(found::contains).findFirst().orElse(null);
    }

    private static Set<Category> matches(String text) {
        Set<Category> categories = EnumSet.noneOf(Category.class);
        if (text == null || text.isBlank()) {
            return categories;
        }
        WORDS.forEach((category, words) -> {
            if (words.matcher(text).find()) {
                categories.add(category);
            }
        });
        return categories;
    }
}
