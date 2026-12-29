package com.example.benefit.domain.policy.entity;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.collection.entity.CollectionSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 정책 기본 정보와 원문 필드. 원문 필드는 수집(DAT-01) 정규화본이며 화면·AI 설명의 근거가 된다.
 * 이 서비스에서는 읽기만 한다.
 */
@Getter
@Entity
@Table(name = "policies")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Policy {

    /** 날짜 없이 신청이 끝났다고만 적힌 신청 기간 글(띄어쓰기 빼고). '마감'은 온통청년 신청기간구분이 '마감'인 정책이다. */
    private static final Set<String> CLOSED_PERIOD_TEXTS = Set.of("마감", "신청마감", "접수마감", "모집마감");

    @Id
    private Long id;

    private String name;

    private String organization;

    /** 대상 지역. NULL=전국, 2자리=시·도 전역, 5자리=시·군·구(법정동 코드 앞자리). 수집(DAT-01)이 채운다. */
    private String regionCode;

    private LocalDateTime applyStartAt;

    private LocalDateTime applyEndAt;

    private boolean applyAlwaysOpen;

    private String applyPeriodText;

    private String sourceUrl;

    @Enumerated(EnumType.STRING)
    private PolicyType policyType;

    private String targetText;

    private String selectionCriteria;

    private String supportContent;

    private String amountText;

    /** 구조화한 금액(원). 금액이 정해지지 않았으면 null */
    private Long amountValue;

    @Enumerated(EnumType.STRING)
    private AmountCycle amountCycle;

    /** 정액이면 true, '최대 OO원'이면 false */
    private boolean amountExact;

    private String supportPeriodText;

    /** 정책이 처음 적재된 시각(수집이 넣음). 목록 '최신 등록순' 기준. */
    @Column(insertable = false, updatable = false)
    private LocalDateTime createdAt;

    /** 원문이 마지막으로 바뀐 시각(수집이 갱신) */
    @Column(insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    /** 수집 원천. 수집하지 않은 정책이면 null */
    @Enumerated(EnumType.STRING)
    private CollectionSource source;

    /** 원천의 정책 ID(정부24 서비스ID, 복지로 servId 등) */
    private String sourcePolicyId;

    /** 원천의 분야 원문(정부24 서비스분야, 복지로 관심주제 등) */
    private String sourceCategory;

    /** 정책 분야(명세 5장). 수집이 원천 분야·정책명으로 정한다. 정하지 못했으면 null */
    @Enumerated(EnumType.STRING)
    private Category category;

    /** 신청처(접수기관) */
    private String applyPlaceText;

    private String applyMethodText;

    /** 온라인 신청 링크 */
    private String applyUrl;

    private String contactText;

    private String lawBasis;

    private String documentsText;

    /** 대상 지역 전체(쉼표로 이은 2·5자리 코드). regionCode가 실제보다 넓을 때만 있고, 자격 판정은 이것을 먼저 본다. 수집(DAT-01)이 채운다. */
    private String regionCodes;

    /** 같은 정책이 여러 개일 때 대표 정책의 ID. null이면 대표이거나 겹치는 정책이 없다. 목록에는 null인 정책만 넣는다. */
    private Long duplicateOf;

    /** 원천이 밝힌 마지막 수정 시각(화면의 '원천 수정'). 원천에 없으면 null */
    private LocalDateTime sourceModifiedAt;

    /** 원문 필드 키 → 내용(값이 있는 것만, 화면 순서). AI 인용·용어 위치의 field 값으로 쓴다. */
    public Map<String, String> sourceTexts() {
        Map<String, String> texts = new LinkedHashMap<>();
        put(texts, "target", targetText);
        put(texts, "selectionCriteria", selectionCriteria);
        put(texts, "supportContent", supportContent);
        put(texts, "amountText", amountText);
        put(texts, "supportPeriod", supportPeriodText);
        put(texts, "applyPeriod", applyPeriodText);
        return texts;
    }

    private static void put(Map<String, String> texts, String key, String value) {
        if (value != null && !value.isBlank()) {
            texts.put(key, value.strip());
        }
    }

    /** 마감일은 모르지만 신청이 끝난 정책인지. 날짜가 있거나 상시 신청이면 그것으로 본다. */
    public boolean isClosedWithoutDate() {
        return !applyAlwaysOpen && applyStartAt == null && applyEndAt == null && saysClosed(applyPeriodText);
    }

    /** 날짜 없이 신청이 끝났다고만 적힌 신청 기간 글인지 */
    public static boolean saysClosed(String applyPeriodText) {
        return applyPeriodText != null && CLOSED_PERIOD_TEXTS.contains(applyPeriodText.replaceAll("\\s", ""));
    }

    /** 대상 지역 코드(여럿이면 쉼표로 이음). null이면 전국. 회원 거주지와 비교할 때는 regionCode 대신 이것을 쓴다. */
    public String getTargetRegions() {
        return regionCodes != null ? regionCodes : regionCode;
    }
}
