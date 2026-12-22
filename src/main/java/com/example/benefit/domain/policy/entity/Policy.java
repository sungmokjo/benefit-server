package com.example.benefit.domain.policy.entity;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.collection.entity.CollectionSource;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    @Id
    private Long id;

    private String name;

    private String organization;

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

    /** 대상 지역 범위. 수집이 원천의 지역 정보로 정한다. 모르면 null */
    @Enumerated(EnumType.STRING)
    private RegionScope regionScope;

    /** 대상 지역(regionScope가 LOCAL일 때), 코드 순 */
    @ElementCollection
    @CollectionTable(name = "policy_regions", joinColumns = @JoinColumn(name = "policy_id"))
    @OrderBy("code")
    private List<PolicyRegion> regions = new ArrayList<>();

    /** 신청처(접수기관) */
    private String applyPlaceText;

    private String applyMethodText;

    /** 온라인 신청 링크 */
    private String applyUrl;

    private String contactText;

    private String lawBasis;

    private String documentsText;

    /** 원천이 밝힌 마지막 수정 시각(화면의 '원천 수정'). 원천에 없으면 null */
    private LocalDateTime sourceModifiedAt;

    /** 원문이 마지막으로 바뀐 시각(수집이 갱신) */
    @Column(insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    public List<PolicyRegion> getRegions() {
        return Collections.unmodifiableList(regions);
    }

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
}
