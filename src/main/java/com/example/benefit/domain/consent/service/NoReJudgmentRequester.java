package com.example.benefit.domain.consent.service;

import com.example.benefit.domain.consent.dto.ConsentUpdateResponse.ReJudgment;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 판정 엔진(ELG-01)이 생기기 전까지 쓰는 기본 구현. 재판정 작업을 만들지 않아 응답의 reJudgment는 null이다.
 * 판정 엔진이 구현을 추가하면 이 클래스를 지운다.
 */
@Component
class NoReJudgmentRequester implements ReJudgmentRequester {

    @Override
    public Optional<ReJudgment> request(Long memberId, String reason) {
        return Optional.empty();
    }
}
