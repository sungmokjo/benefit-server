-- DOC-02 검토 목록에 보여줄 파일 이름, 가린 텍스트 암호화 (API-045·046, GET /api/v1/me/document-reviews) (MySQL)
-- DOC-02 검토 목록에 보여줄 파일 이름. 경로를 떼고 고유식별정보를 가린 값만 남긴다(원본 파일은 여전히 저장하지 않는다).
ALTER TABLE document_reviews ADD COLUMN file_name VARCHAR(255);

-- 가린 텍스트에도 이름·주소·소득이 남아 있어 암호화해 저장한다. 암호문은 평문보다 길어서 칸을 넓힌다.
ALTER TABLE document_reviews MODIFY COLUMN masked_text MEDIUMTEXT;
-- 전에 평문으로 저장한 텍스트는 지운다. 다른 서류와 성명을 맞춰 볼 때만 쓰던 값이라 검토 결과는 그대로다.
UPDATE document_reviews SET masked_text = NULL;
