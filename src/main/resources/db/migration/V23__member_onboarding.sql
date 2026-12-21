-- ONB-03 상황 입력 / PRF-01 내 정보 영속화 (API-015·016·017·018·019) (MySQL)

-- 회원당 한 행. 온보딩 진행 상태·세그먼트를 담는다. 행이 없으면 미시작으로 본다.
CREATE TABLE member_onboardings (
    member_id    BIGINT       NOT NULL,
    status       VARCHAR(20)  NOT NULL,                 -- NOT_STARTED / IN_PROGRESS / COMPLETED
    segment      VARCHAR(30)  NULL,                     -- SEG-01 미구현: 당분간 NULL(응답 시 DEFAULT 보정)
    completed_at TIMESTAMP(6) NULL,                     -- 완료 전이면 NULL
    created_at   TIMESTAMP(6) NOT NULL,
    updated_at   TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 회원·단계당 한 행. 단계 응답을 암호화한 JSON 한 덩어리로 저장한다(소득·재산 등 평문 금지).
CREATE TABLE member_onboarding_answers (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    member_id   BIGINT       NOT NULL,
    step        VARCHAR(20)  NOT NULL,                  -- BASIC / HOUSEHOLD / EDUCATION / ECONOMY / EMPLOYMENT / HOUSING / OTHER
    answers_enc LONGTEXT     NOT NULL,                  -- AES-GCM 암호문(base64). 평문은 저장하지 않는다
    created_at  TIMESTAMP(6) NOT NULL,
    updated_at  TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_member_onboarding_answers_member_step UNIQUE (member_id, step)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
