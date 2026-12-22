-- NTF-01 관심 정책 (API-048~050) (MySQL)
-- V25~V29는 동의(feature/consent) 브랜치가 쓰므로 V30부터 쓴다.
-- 정책이 원천에서 사라져도 목록에 남겨야 해서 policies에 FK를 걸지 않고 이름을 함께 저장한다.
CREATE TABLE favorites (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    member_id         BIGINT       NOT NULL,
    policy_id         BIGINT       NOT NULL,
    policy_name       VARCHAR(300) NOT NULL,   -- 저장할 때의 정책 이름
    policy_updated_at DATETIME(6)  NULL,       -- 저장할 때의 policies.updated_at — 이후 바뀌면 '내용 변경'
    saved_at          DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_favorites_member_policy UNIQUE (member_id, policy_id),
    KEY idx_favorites_policy (policy_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
