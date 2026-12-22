package com.example.benefit.domain.referencevalue.service;

import com.example.benefit.domain.referencevalue.entity.ReferenceType;

/**
 * 기준값이 승인돼 활성화됐다. 판정 엔진(ELG-01)이 이 값을 쓰는 규칙의 정책 → 영향 사용자를 재판정 큐에 넣는다.
 */
public record ReferenceValueActivatedEvent(Long referenceId, ReferenceType refType, int year) {
}
