-- 1:1 문의 답변을 메일로도 받을 주소 (API-124) (MySQL)
-- V39~V42는 진행 중인 다른 브랜치(feature/figma-alignment·frontend-alignment·region·collection-adapters)가 쓴다.
ALTER TABLE inquiries ADD COLUMN reply_email VARCHAR(320) NULL AFTER content;
