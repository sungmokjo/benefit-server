-- DOC-02 검토 목록에 보여줄 파일 이름 (GET /api/v1/me/document-reviews, 노션 API 번호 없음) (MySQL)
-- DOC-02 검토 목록에 보여줄 파일 이름. 경로를 떼고 고유식별정보를 가린 값만 남긴다(원본 파일은 여전히 저장하지 않는다).
ALTER TABLE document_reviews ADD COLUMN file_name VARCHAR(255);
