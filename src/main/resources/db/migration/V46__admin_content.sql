-- ADM-04 운영자 콘텐츠 관리 (API-131~148) (MySQL)
-- 공지·FAQ·배너 테이블(V16)에 운영용 컬럼을 더하고, 첨부 파일 테이블을 만든다.
-- 공개 API(API-120~123)는 같은 테이블을 새 컬럼 없이 읽으므로, 새 컬럼은 모두 기본값이 있거나 NULL을 허용한다.

-- 첨부 파일 --------------------------------------------------------------------
-- 서버 컨테이너는 배포할 때마다 새로 만들어져 디스크에 둔 파일이 사라지므로 DB에 둔다.
-- 목록·검증에서 내용까지 읽지 않도록 내용은 다른 테이블에 둔다.
CREATE TABLE content_files (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    file_name    VARCHAR(255) NOT NULL,
    content_type VARCHAR(50)  NOT NULL,              -- application/pdf / image/jpeg / image/png
    file_size    BIGINT       NOT NULL,              -- 바이트
    uploaded_by  VARCHAR(100) NOT NULL,              -- 올린 운영자 ID
    created_at   DATETIME(6)  NOT NULL,
    unlinked_at  DATETIME(6)  NOT NULL,              -- 마지막으로 연결이 끊긴 시각(올린 직후에는 올린 시각). 24시간 뒤에도 연결이 없으면 지운다
    PRIMARY KEY (id)
);
CREATE INDEX idx_content_files_unlinked ON content_files (unlinked_at);

CREATE TABLE content_file_data (
    file_id BIGINT   NOT NULL,
    content LONGBLOB NOT NULL,
    PRIMARY KEY (file_id),
    CONSTRAINT fk_content_file_data_file FOREIGN KEY (file_id) REFERENCES content_files (id) ON DELETE CASCADE
);

-- 공지사항 ---------------------------------------------------------------------
-- 공개 API(API-120·121)는 published_at이 지금보다 이른 공지만 보여준다. 그래서 published_at은 게시 중·예약 공지에만 넣고
-- 임시 저장·숨김·삭제한 공지는 NULL로 둔다.
--   category: IMPORTANT / UPDATE / INFO, status: DRAFT / SCHEDULED / PUBLISHED / HIDDEN
--   scheduled_at: 예약(SCHEDULED)일 때만, original_published_at: 숨기거나 삭제한 동안 옮겨 두는 원래 게시 시각
--   created_by·created_by_name: 등록한 운영자 ID와 그때의 이름, idempotency_key: 등록 요청의 Idempotency-Key
--   deleted_at: 소프트 삭제
ALTER TABLE notices MODIFY COLUMN published_at TIMESTAMP(6) NULL;
ALTER TABLE notices
    ADD COLUMN category              VARCHAR(20)   NOT NULL DEFAULT 'INFO',
    ADD COLUMN status                VARCHAR(20)   NOT NULL DEFAULT 'PUBLISHED',
    ADD COLUMN scheduled_at          TIMESTAMP(6)  NULL,
    ADD COLUMN original_published_at TIMESTAMP(6)  NULL,
    ADD COLUMN link_label            VARCHAR(100)  NULL,
    ADD COLUMN link_url              VARCHAR(1000) NULL,
    ADD COLUMN created_by            VARCHAR(100)  NULL,
    ADD COLUMN created_by_name       VARCHAR(100)  NULL,
    ADD COLUMN idempotency_key       VARCHAR(100)  NULL,
    ADD COLUMN version               BIGINT        NOT NULL DEFAULT 1,
    ADD COLUMN deleted_at            TIMESTAMP(6)  NULL;
ALTER TABLE notices ADD CONSTRAINT uk_notices_idempotency UNIQUE (created_by, idempotency_key);
CREATE INDEX idx_notices_status ON notices (status, scheduled_at);
UPDATE notices SET status = 'SCHEDULED', scheduled_at = published_at WHERE published_at > CURRENT_TIMESTAMP(6);

CREATE TABLE notice_attachments (
    notice_id        BIGINT NOT NULL,
    attachment_order INT    NOT NULL,
    file_id          BIGINT NOT NULL,
    PRIMARY KEY (notice_id, attachment_order),
    CONSTRAINT fk_notice_attachments_notice FOREIGN KEY (notice_id) REFERENCES notices (id) ON DELETE CASCADE,
    CONSTRAINT fk_notice_attachments_file FOREIGN KEY (file_id) REFERENCES content_files (id)
);

-- 공지를 고정하기 전에 잠그는 한 줄. 동시에 고정해도 3개를 넘지 않게 한 번에 하나씩 처리한다.
-- 공지 행을 잠그면, 공지가 하나도 없을 때 동시에 등록하는 요청끼리 교착 상태가 된다.
CREATE TABLE notice_pin_lock (
    id INT NOT NULL,
    PRIMARY KEY (id)
);
INSERT INTO notice_pin_lock (id) VALUES (1);

-- FAQ --------------------------------------------------------------------------
ALTER TABLE faqs ADD COLUMN version BIGINT NOT NULL DEFAULT 1;

-- 배너 -------------------------------------------------------------------------
-- image_file_id: 올린 이미지(image_url은 이 파일을 여는 주소), alt_text: 이미지를 못 보는 사람에게 읽어 줄 설명
ALTER TABLE banners
    ADD COLUMN image_file_id BIGINT       NULL,
    ADD COLUMN alt_text      VARCHAR(200) NOT NULL DEFAULT '',
    ADD COLUMN version       BIGINT       NOT NULL DEFAULT 1;
ALTER TABLE banners ADD CONSTRAINT fk_banners_image_file FOREIGN KEY (image_file_id) REFERENCES content_files (id);
