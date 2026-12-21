package com.example.benefit.benefit;

import com.example.benefit.common.dto.PolicyCard;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 맞춤 혜택 서비스 (BEN-01/ELG-02, 혜택 탐색). 현재 스텁.
 */
@Service
public class BenefitService {

    /** API-034: 내 맞춤 혜택 목록(판정 반영). */
    public List<PolicyCard> myBenefits(Long memberId, int page, int size) {
        // TODO: 회원 판정 결과 기반 맞춤 목록 조회
        return List.of();
    }

    public long count(Long memberId) {
        return 0;
    }
}
