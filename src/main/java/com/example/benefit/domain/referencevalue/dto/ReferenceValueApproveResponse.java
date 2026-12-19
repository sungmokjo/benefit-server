package com.example.benefit.domain.referencevalue.dto;

import com.example.benefit.domain.referencevalue.entity.ReferenceStatus;

public record ReferenceValueApproveResponse(Long referenceId, ReferenceStatus status, ReJudgmentQueued reJudgmentQueued) {

    /**
     * 재판정 큐에 넣은 대상 집계. 판정 엔진(ELG-01)이 생기기 전에는 기준값을 쓰는 규칙이 없어 0이다.
     */
    public record ReJudgmentQueued(int policies, int users) {
    }
}
