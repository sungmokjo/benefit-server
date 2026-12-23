package com.example.benefit.domain.applicationguide.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 저장된 신청 단계(운영자). 사용자에게 숨긴 초안(verified=false)도 준다. 저장(API-089)이 전체를 교체하므로,
 * 요청과 같은 이름으로 줘서 고친 뒤 그대로 다시 보낼 수 있다.
 *
 * @param updatedAt 마지막으로 저장한 시각. 저장한 적이 없으면 null
 */
public record ApplicationStepsResponse(Long policyId, List<Step> steps, List<String> afterApply, boolean verified,
                                       OffsetDateTime updatedAt) {

    public record Step(int no, String text, String sourceUrl) {
    }
}
