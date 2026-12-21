-- BEN-02 정책 기본 정보·원문 필드. 관심 정책·신청 캘린더·알림이 신청 기간과 변경 시각을 쓴다 (API-035·036·048·049·050·051) (MySQL)

-- 정책당 한 행. 수집(DAT-01) 정규화본이 채우고 서비스 API는 읽기만 한다.
-- updated_at은 행의 값이 실제로 바뀔 때 MySQL이 갱신한다(같은 값으로 다시 저장하면 그대로).
-- 관심 정책의 '내용 변경' 표시와 POLICY_CHANGED 알림은 updated_at을 기준으로 삼는다.
CREATE TABLE policies (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    name                VARCHAR(300)  NOT NULL,
    organization        VARCHAR(200)  NULL,
    policy_type         VARCHAR(20)   NULL,                   -- CASH / VOUCHER / LOAN / REDUCTION / SERVICE / SCHOLARSHIP
    apply_start_at      DATETIME(6)   NULL,                   -- 신청 시작(한국 시간). NULL이면 원천에 없음
    apply_end_at        DATETIME(6)   NULL,                   -- 신청 마감(한국 시간). 원천에 2099-12-31 같은 값이 와서 DATETIME
    apply_always_open   BOOLEAN       NOT NULL DEFAULT FALSE, -- 상시 신청이면 TRUE(시작·마감은 NULL)
    apply_period_text   VARCHAR(500)  NULL,                   -- 날짜로 바꿀 수 없는 원문 신청 기간(예: 예산 소진 시까지)
    source_url          VARCHAR(1000) NULL,
    target_text         VARCHAR(2000) NULL,
    selection_criteria  VARCHAR(2000) NULL,
    support_content     VARCHAR(2000) NULL,
    amount_text         VARCHAR(300)  NULL,
    amount_value        BIGINT        NULL,                   -- 구조화한 금액(원). '실비 지원'처럼 금액이 없으면 NULL
    amount_cycle        VARCHAR(20)   NULL,                   -- MONTHLY / YEARLY / ONCE
    amount_exact        BOOLEAN       NOT NULL DEFAULT FALSE, -- 정액이면 TRUE, '최대 OO원'이면 FALSE
    support_period_text VARCHAR(300)  NULL,
    created_at          TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at          TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_policies_apply_start (apply_start_at),
    KEY idx_policies_apply_end (apply_end_at),
    KEY idx_policies_created (created_at),
    KEY idx_policies_updated (updated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
