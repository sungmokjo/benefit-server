-- ONB-04 판정 보완 질문 응답 기록 (API-021). 30일 재질문 억제·'모름' 재노출 방지용.
-- 실제 값은 프로필(member_onboarding_answers)에 암호화 저장하고, 여기엔 필드·판정·시각만 남긴다.
CREATE TABLE member_followup_answers (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    member_id   BIGINT       NOT NULL,
    field       VARCHAR(60)  NOT NULL,                  -- 보완 입력 프로필 필드 key
    resolution  VARCHAR(20)  NOT NULL,                  -- ANSWERED / UNKNOWN / DECLINED
    answered_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_member_followup_answers_member_field UNIQUE (member_id, field)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
