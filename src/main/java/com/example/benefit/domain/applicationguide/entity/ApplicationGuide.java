package com.example.benefit.domain.applicationguide.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 정책의 신청 방법(APL-01). 채널·링크·기관·원문은 수집본이고, 단계와 신청 후 과정은 운영자 검수본이다.
 */
@Getter
@Entity
@Table(name = "policy_application_guides")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApplicationGuide {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long policyId;
    private Boolean onlineAvailable;
    private Boolean offlineAvailable;
    private String applyUrl;
    private Boolean applyUrlHealthy;
    private LocalDateTime applyUrlCheckedAt;
    private String agencyName;
    private String agencyContact;
    private String agencyHomepageUrl;
    /** 주소지 관할 기관을 골라야 하는 정책이면 regional_agencies.agency_type, 아니면 null */
    private String regionalAgencyType;
    private String rawApplyMethod;
    private boolean stepsVerified;
    private LocalDateTime stepsUpdatedAt;

    @ElementCollection
    @CollectionTable(name = "policy_application_steps", joinColumns = @JoinColumn(name = "guide_id"))
    @OrderColumn(name = "step_order")
    private List<ApplicationStep> steps = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "policy_after_apply_steps", joinColumns = @JoinColumn(name = "guide_id"))
    @OrderColumn(name = "step_order")
    private List<AfterApplyStep> afterApplySteps = new ArrayList<>();

    public static ApplicationGuide forPolicy(Long policyId) {
        ApplicationGuide guide = new ApplicationGuide();
        guide.policyId = policyId;
        return guide;
    }

    public void replaceSteps(List<ApplicationStep> steps, List<AfterApplyStep> afterApplySteps,
                             boolean verified, LocalDateTime now) {
        this.steps.clear();
        this.steps.addAll(steps);
        this.afterApplySteps.clear();
        this.afterApplySteps.addAll(afterApplySteps);
        this.stepsVerified = verified;
        this.stepsUpdatedAt = now;
    }

    /** 검수를 마치고 게시한 단계가 있으면 true. 없으면 사용자에게 원문을 보여준다. */
    public boolean hasPublishedSteps() {
        return stepsVerified && !steps.isEmpty();
    }

    public boolean choosesAgencyByRegion() {
        return regionalAgencyType != null;
    }

    public List<ApplicationStep> getSteps() {
        return List.copyOf(steps);
    }

    public List<AfterApplyStep> getAfterApplySteps() {
        return List.copyOf(afterApplySteps);
    }
}
