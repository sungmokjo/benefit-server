package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.PolicyDetailResponse;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.Segment;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 정책 조회 서비스 (BEN-02, 혜택 탐색). 현재 스텁.
 */
@Service
public class PolicyService {

    static final String DISCLAIMER = "최종 지원 여부는 담당 기관 심사로 결정됩니다";

    /** API-035: 정책 상세. memberId가 있으면 내 판정을 함께 준다(없으면 null). */
    public PolicyDetailResponse getDetail(Long policyId, Long memberId) {
        // TODO: 정책 원문·판정 근거(ELG-01) 조회
        PolicyCard card = new PolicyCard(
                policyId, null, null, null, null, null, null,
                null, null, false, null, null, null, false, false, null);
        return new PolicyDetailResponse(card, null, List.of(), null, DISCLAIMER);
    }

    /** API-116: 대상(세그먼트)별 정책 목록. */
    public List<PolicyCard> bySegment(Segment segment, Long memberId, int page, int size) {
        // TODO: 세그먼트 매핑(SEG-01) 기준 정책 조회
        return List.of();
    }

    public long countBySegment(Segment segment) {
        return 0;
    }
}
