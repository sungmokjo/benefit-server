package com.example.benefit.domain.consent.service;

import com.example.benefit.domain.consent.dto.ConsentUpdateResponse.ReJudgment;
import java.util.Optional;

/**
 * 민감정보 동의 철회 후 재판정 요청 포트. 판정 엔진(ELG-01)이 구현하며, 작업이 없으면 empty.
 */
public interface ReJudgmentRequester {

    Optional<ReJudgment> request(Long memberId, String reason);
}
