package com.example.benefit.privacy.dto;

/** API-025 개인정보 항목 삭제 결과. */
public record ProfileItemDeleteResponse(String deletedItem, ReJudgment reJudgment) {

    /** 재판정 작업. status: RUNNING */
    public record ReJudgment(String status, String jobId) {
    }
}
