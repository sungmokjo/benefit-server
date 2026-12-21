package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.MissedBenefitsResponse;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 놓친 혜택·모집 예정 서비스 (MIS-01, 혜택 탐색). 현재 스텁.
 */
@Service
public class MissedBenefitService {

    /** API-037: 놓친 혜택(마감 지남)·모집 예정 정책. */
    public MissedBenefitsResponse getMissedBenefits(Long memberId) {
        // TODO: 회원 판정 기준 마감 지난/모집 예정 정책 조회
        return new MissedBenefitsResponse(List.of(), List.of());
    }
}
