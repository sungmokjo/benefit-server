package com.example.benefit.privacy;

/**
 * 개인정보 처리 정지 요청 상태.
 */
public enum SuspensionRequestStatus {
    RECEIVED,   // 접수
    COMPLETED,  // 처리 완료(회원이 다시 켤 때까지 정지함, ProcessingSuspension)
    REJECTED    // 거절(법령상 처리해야 하는 경우 등, 사유를 알린다)
}
