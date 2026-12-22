-- DAT-01 수집 정규화: 정책의 원천·원천 정책 ID·원천 수정 시각과 상세 화면에 쓰는 신청처·신청 방법·신청 링크·문의처·근거 법령·구비서류 (API-083·035) (MySQL)

-- 수집이 원천 응답(policy_raw)을 정규화해 policies에 넣는다(DAT-01 처리 로직 3).
-- (source, source_policy_id)로 같은 원천의 같은 정책을 찾아 고친다. 원천이 다르면 같은 정책이라도 행을 따로 둔다(자동 병합 안 함, 처리 로직 4).
-- 수집은 내용 열이 하나라도 바뀔 때만 행을 고친다(updated_at과 POLICY_CHANGED가 같은 내용의 재수집에 흔들리지 않게).
ALTER TABLE policies ADD COLUMN source VARCHAR(30) NULL;              -- GOV24 / BOKJIRO_CENTRAL / BOKJIRO_LOCAL / YOUTH_CENTER / KOSAF. NULL이면 수집하지 않은 정책
ALTER TABLE policies ADD COLUMN source_policy_id VARCHAR(100) NULL;   -- 원천의 정책 ID(정부24 서비스ID, 복지로 servId, 온통청년 plcyNo, 한국장학재단은 기관·상품명 해시). NULL이면 수집하지 않은 정책
ALTER TABLE policies ADD COLUMN source_category VARCHAR(300) NULL;    -- 원천의 분야 원문(정부24 서비스분야, 복지로 관심주제 등). 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN apply_place_text VARCHAR(500) NULL;   -- 신청처(접수기관). 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN apply_method_text TEXT NULL;          -- 신청 방법 원문. 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN apply_url VARCHAR(1000) NULL;         -- 온라인 신청 링크(http·https). 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN contact_text VARCHAR(500) NULL;       -- 문의처. 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN law_basis VARCHAR(1000) NULL;         -- 근거 법령. 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN documents_text TEXT NULL;             -- 구비서류 원문. 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN source_modified_at TIMESTAMP(6) NULL; -- 원천이 밝힌 마지막 수정 시각(한국 시간, 화면의 '원천 수정'). 원천에 없으면 NULL
ALTER TABLE policies ADD CONSTRAINT uk_policies_source_policy UNIQUE (source, source_policy_id);

-- 원천의 지원 대상·선정 기준·지원 내용에는 2,000자를 넘는 글이 있어 TEXT로 늘린다.
ALTER TABLE policies MODIFY COLUMN target_text TEXT NULL;
ALTER TABLE policies MODIFY COLUMN selection_criteria TEXT NULL;
ALTER TABLE policies MODIFY COLUMN support_content TEXT NULL;
