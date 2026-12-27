package com.example.benefit.domain.consent.service;

import com.example.benefit.domain.consent.entity.ConsentType;

/**
 * 선택 동의 철회 시 해당 데이터를 즉시 파기하는 포트(ONB-02 처리 로직 5).
 * 데이터를 가진 기능이 구현한다. 예: 서류 검토(DOC-02)는 업로드 동의 철회 시 검토본을, 상황 입력(ONB-03)은 민감정보 동의
 * 철회 시 민감 항목의 답을 지운다. 예약 알림(NTF)도 그 기능이 생기면 여기에 구현을 더한다.
 */
public interface ConsentWithdrawalHandler {

    boolean supports(ConsentType type);

    /** 철회를 저장하는 트랜잭션 안에서 불린다. */
    WithdrawalEffect onWithdrawn(Long memberId, ConsentType type);
}
