package com.example.benefit.domain.consent.dto;

import java.util.List;

/** API-012 응답. consents는 요청에 넣은 항목의 저장 후 상태. */
public record ConsentUpdateResponse(List<ConsentState> consents, Effects effects) {

    /**
     * @param purgedFields           파기한 항목(선택 동의 철회 시)
     * @param cancelledNotifications 취소한 예약 알림 수
     * @param reJudgment             재판정 작업. 없으면 null
     */
    public record Effects(List<String> purgedFields, int cancelledNotifications, ReJudgment reJudgment) {
    }

    public record ReJudgment(String jobId, String status) {
    }
}
