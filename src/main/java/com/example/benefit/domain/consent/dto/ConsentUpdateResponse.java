package com.example.benefit.domain.consent.dto;

import java.util.List;

/** API-012 응답. consents는 요청에 넣은 항목의 저장 후 상태. */
public record ConsentUpdateResponse(List<ConsentState> consents, Effects effects) {

    /**
     * @param purgedFields           파기한 항목(선택 동의 철회 시). 민감정보면 답을 지운 질문의 key(disability 등)와
     *                               healthDocumentReviews(건강 정보 서류 검토), 서류 업로드면 documentReviews
     * @param cancelledNotifications 취소한 예약 알림 수
     * @param reJudgment             재판정 작업. 없으면 null
     */
    public record Effects(List<String> purgedFields, int cancelledNotifications, ReJudgment reJudgment) {
    }

    public record ReJudgment(String jobId, String status) {
    }
}
