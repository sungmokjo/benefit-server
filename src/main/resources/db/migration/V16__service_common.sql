-- 서비스 공통: 공지사항(API-120·121), 배너(122), FAQ(123), 1:1 문의(124·125), 약관·정책 문서(126·127) (MySQL)
-- 등록·수정 운영 API는 명세에 없어 당분간 DB로 직접 관리한다.

CREATE TABLE notices (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    title        VARCHAR(200) NOT NULL,
    content      TEXT         NOT NULL,
    pinned       BOOLEAN      NOT NULL DEFAULT FALSE,
    published_at TIMESTAMP(6) NOT NULL,              -- 이 시각부터 노출
    created_at   TIMESTAMP(6) NOT NULL,
    updated_at   TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_notices_published (published_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE banners (
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    title      VARCHAR(100)  NOT NULL,
    image_url  VARCHAR(1000) NOT NULL,
    link_url   VARCHAR(1000) NULL,
    sort_order INT           NOT NULL DEFAULT 0,
    active     BOOLEAN       NOT NULL DEFAULT TRUE,
    start_at   TIMESTAMP(6)  NULL,                   -- NULL이면 시작 제한 없음
    end_at     TIMESTAMP(6)  NULL,                   -- NULL이면 종료 제한 없음
    created_at TIMESTAMP(6)  NOT NULL,
    updated_at TIMESTAMP(6)  NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE faqs (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    category   VARCHAR(30)  NOT NULL,                -- ACCOUNT / BENEFIT / JUDGMENT / APPLICATION / PRIVACY / ETC
    question   VARCHAR(300) NOT NULL,
    answer     TEXT         NOT NULL,
    sort_order INT          NOT NULL DEFAULT 0,
    visible    BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_faqs_category (category, sort_order)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE inquiries (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    member_id   BIGINT       NOT NULL,
    category    VARCHAR(30)  NOT NULL,               -- ACCOUNT / BENEFIT / JUDGMENT / APPLICATION / BUG / ETC
    title       VARCHAR(100) NOT NULL,
    content     TEXT         NOT NULL,
    status      VARCHAR(20)  NOT NULL,               -- RECEIVED / ANSWERED
    answer      TEXT         NULL,
    answered_at TIMESTAMP(6) NULL,
    created_at  TIMESTAMP(6) NOT NULL,
    updated_at  TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_inquiries_member (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 개정 시 행을 추가한다. effective_from이 오늘 이전인 것 중 가장 최근이 현재 버전.
CREATE TABLE legal_documents (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    type           VARCHAR(30)  NOT NULL,            -- TERMS / PRIVACY_POLICY / PRIVACY_REQUIRED / SENSITIVE / NOTIFICATION / DOCUMENT_UPLOAD
    version        VARCHAR(20)  NOT NULL,
    title          VARCHAR(100) NOT NULL,
    content        LONGTEXT     NOT NULL,
    effective_from DATE         NOT NULL,
    created_at     TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_legal_documents_type_version UNIQUE (type, version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 초기 데이터 ----------------------------------------------------------------

-- 약관·처리방침은 개발용 자리 표시 문구다. 운영 전 법무 검토를 거친 전문으로 새 버전을 등록한다.
INSERT INTO legal_documents (type, version, title, content, effective_from, created_at)
VALUES ('TERMS', '2026-12-01', '서비스 이용약관',
        '[개발용 초안] 서비스 이용약관 전문이 들어갈 자리입니다. 운영 전 법무 검토를 거친 문구로 교체합니다.',
        '2026-12-01', CURRENT_TIMESTAMP(6));
INSERT INTO legal_documents (type, version, title, content, effective_from, created_at)
VALUES ('PRIVACY_POLICY', '2026-12-01', '개인정보 처리방침',
        '[개발용 초안] 개인정보 처리방침 전문이 들어갈 자리입니다. 운영 전 법무 검토를 거친 문구로 교체합니다.',
        '2026-12-01', CURRENT_TIMESTAMP(6));

INSERT INTO faqs (category, question, answer, sort_order, visible, created_at, updated_at)
VALUES ('JUDGMENT', '판정 결과가 나오면 혜택을 꼭 받을 수 있나요?',
        '아니요. 판정 결과는 입력한 정보와 공고 기준을 비교한 참고용이에요. 최종 지원 여부는 담당 기관 심사로 결정됩니다.',
        1, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));
INSERT INTO faqs (category, question, answer, sort_order, visible, created_at, updated_at)
VALUES ('JUDGMENT', '''추가 정보 확인 필요''는 무슨 뜻인가요?',
        '판정에 필요한 정보 중 아직 입력하지 않았거나 ''모름''으로 답한 항목이 있다는 뜻이에요. 정보를 보완하면 결과가 더 정확해져요.',
        2, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));
INSERT INTO faqs (category, question, answer, sort_order, visible, created_at, updated_at)
VALUES ('BENEFIT', '정책 정보는 어디에서 가져오나요?',
        '정부24, 복지로, 온통청년, 한국장학재단 등 공공데이터를 수집해 보여드려요. 각 정책 화면에서 출처와 갱신일을 확인할 수 있어요.',
        1, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));
INSERT INTO faqs (category, question, answer, sort_order, visible, created_at, updated_at)
VALUES ('APPLICATION', '여기서 바로 신청할 수 있나요?',
        '신청은 각 정책의 공식 신청 사이트나 담당 기관에서 해요. 정책 상세 화면의 신청 방법 안내를 참고해 주세요.',
        1, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));
INSERT INTO faqs (category, question, answer, sort_order, visible, created_at, updated_at)
VALUES ('ACCOUNT', '어떤 방법으로 로그인할 수 있나요?',
        '카카오 또는 네이버 계정으로 로그인할 수 있어요.',
        1, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));
INSERT INTO faqs (category, question, answer, sort_order, visible, created_at, updated_at)
VALUES ('PRIVACY', '입력한 소득·재산 정보는 어떻게 관리되나요?',
        '판정에만 쓰고 암호화해 보관해요. 마이페이지에서 항목별로 삭제하거나 탈퇴하면 바로 파기돼요.',
        1, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));
