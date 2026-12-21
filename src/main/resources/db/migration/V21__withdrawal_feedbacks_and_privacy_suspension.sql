-- 탈퇴 이유 통계(API-026, 회원과 연결하지 않음) / 개인정보 처리 정지 요청(PRF-02) (MySQL)

CREATE TABLE member_withdrawal_feedbacks (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    reason     VARCHAR(40)  NOT NULL,                -- WithdrawalReason
    detail     VARCHAR(200) NULL,                    -- 기타 입력
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE privacy_suspension_requests (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    member_id      BIGINT       NOT NULL,
    content        TEXT         NOT NULL,            -- 정지를 원하는 처리와 이유
    status         VARCHAR(20)  NOT NULL,            -- RECEIVED / COMPLETED / REJECTED
    result_message TEXT         NULL,
    processed_at   TIMESTAMP(6) NULL,
    created_at     TIMESTAMP(6) NOT NULL,
    updated_at     TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_privacy_suspension_member (member_id),
    KEY idx_privacy_suspension_status (status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
