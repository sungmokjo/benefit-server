package com.example.benefit.privacy.dto;

/** API-025 개인정보 항목 삭제 결과. */
public record ProfileItemDeleteResponse(String deletedItem, ReJudgment reJudgment) {

    /**
     * 재판정 작업(판정 API의 작업 ID·상태). status: QUEUED / RUNNING / DONE / FAILED.
     * 지울 항목이 이미 없었으면 reJudgment는 null(재판정 안 함).
     */
    public record ReJudgment(String status, String jobId) {
    }
}
