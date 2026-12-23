-- 1:1 문의 답변을 메일로도 받을 주소 (API-124) (MySQL)
ALTER TABLE inquiries ADD COLUMN reply_email VARCHAR(320) NULL AFTER content;
