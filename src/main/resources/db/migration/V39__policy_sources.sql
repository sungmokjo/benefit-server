-- DAT-01 수집 정규화: 정책의 원천·원천 정책 ID·원천 수정 시각·분야, 상세 화면에 쓰는 신청처·신청 방법·신청 링크·문의처·근거 법령·구비서류, 정부24 지원조건, 원천 간 같은 정책 병합, 대상 지역 (API-083·035·036) (MySQL)

-- 수집이 원천 응답(policy_raw)을 정규화해 policies에 넣는다(DAT-01 처리 로직 3).
-- (source, source_policy_id)로 같은 원천의 같은 정책을 찾아 고친다. 다른 원천의 같은 정책(정책명·기관이 같음)은 행을 새로 만들지 않고 먼저 들어온 정책에 합친다(policy_merged_sources).
-- 수집은 내용 열이 하나라도 바뀔 때만 행을 고친다(updated_at과 POLICY_CHANGED가 같은 내용의 재수집에 흔들리지 않게).
-- 수집이 원문에서 뽑은 값(분야 category, 금액 amount_*)만 바뀌면 updated_at은 그대로 두고 그 열만 고친다(뽑는 규칙을 고쳐도 '내용 변경' 알림이 가지 않게).
ALTER TABLE policies ADD COLUMN source VARCHAR(30) NULL;              -- GOV24 / BOKJIRO_CENTRAL / BOKJIRO_LOCAL / YOUTH_CENTER / KOSAF. NULL이면 수집하지 않은 정책
ALTER TABLE policies ADD COLUMN source_policy_id VARCHAR(100) NULL;   -- 원천의 정책 ID(정부24 서비스ID, 복지로 servId, 온통청년 plcyNo, 한국장학재단은 기관·상품명 해시). NULL이면 수집하지 않은 정책
ALTER TABLE policies ADD COLUMN source_category VARCHAR(300) NULL;    -- 원천의 분야 원문(정부24 서비스분야, 복지로 관심주제 등). 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN category VARCHAR(30) NULL;            -- 정책 분야(명세 5장): SCHOLARSHIP_EDU / HOUSING / EMPLOYMENT / ASSET / LIVING / FAMILY / HEALTH. 원천 분야·정책명으로 정하고, 정하지 못하면 NULL
ALTER TABLE policies ADD COLUMN apply_place_text VARCHAR(500) NULL;   -- 신청처(접수기관). 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN apply_method_text TEXT NULL;          -- 신청 방법 원문. 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN apply_url VARCHAR(1000) NULL;         -- 온라인 신청 링크(http·https). 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN contact_text VARCHAR(500) NULL;       -- 문의처. 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN law_basis VARCHAR(1000) NULL;         -- 근거 법령. 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN documents_text TEXT NULL;             -- 구비서류 원문. 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN source_modified_at TIMESTAMP(6) NULL; -- 원천이 밝힌 마지막 수정 시각(한국 시간, 화면의 '원천 수정'). 원천에 없으면 NULL
ALTER TABLE policies ADD COLUMN merge_key VARCHAR(255) NULL;          -- 원천 간 같은 정책을 알아보는 병합 키(띄어쓰기·기호를 뺀 정책명|기관, PolicyMergeKeys). 정책명·기관이 없거나 수집하지 않은 정책이면 NULL
ALTER TABLE policies ADD COLUMN region_scope VARCHAR(20) NULL;        -- 대상 지역 범위: NATIONWIDE(전국) / LOCAL(policy_regions의 지역). 원천에서 알 수 없으면 NULL
ALTER TABLE policies ADD CONSTRAINT uk_policies_source_policy UNIQUE (source, source_policy_id);
CREATE INDEX idx_policies_category ON policies (category);
CREATE INDEX idx_policies_merge_key ON policies (merge_key);

-- 원천의 지원 대상·선정 기준·지원 내용에는 2,000자를 넘는 글이 있어 TEXT로 늘린다.
ALTER TABLE policies MODIFY COLUMN target_text TEXT NULL;
ALTER TABLE policies MODIFY COLUMN selection_criteria TEXT NULL;
ALTER TABLE policies MODIFY COLUMN support_content TEXT NULL;

-- 정부24 지원조건(supportConditions)의 JA 코드(DAT-01 출력 데이터). 해당하는 조건('Y')과 대상 나이(JA0110 시작·JA0111 끝)만 둔다.
-- 수집할 때마다 그 정책의 행을 원천 값으로 바꾼다. 자격 판정 규칙은 이 값을 바로 쓰지 않고 운영자 검수(ADM-01)를 거쳐 만든다.
CREATE TABLE policy_conditions_gov24 (
    policy_id       BIGINT      NOT NULL,
    ja_code         VARCHAR(10) NOT NULL, -- 정부24 지원조건 코드(JA0101 등)
    condition_value VARCHAR(20) NOT NULL, -- 'Y' 또는 나이(JA0110·JA0111)
    PRIMARY KEY (policy_id, ja_code),
    CONSTRAINT fk_policy_conditions_gov24_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);

-- 원천 간 같은 정책(DAT-01 자동 병합). 다른 원천에서 수집한 정책 가운데 병합 키(merge_key)가 같고 이 원천을 아직 합치지 않은 정책이
-- 딱 하나 있으면, 이 원천의 정책은 policies에 행을 새로 만들지 않고 그 정책에 합쳐 여기에 적는다.
-- 합친 원천은 정책 내용을 바꾸지 않는다(원문은 policy_raw에 남는다). 정부24 지원조건만 합친 정책에 넣는다.
-- 같은 원천의 정책끼리는 합치지 않고(원천이 서로 다른 정책으로 둔 것), 후보가 둘 이상이면 어느 쪽인지 모르므로 합치지 않는다.
CREATE TABLE policy_merged_sources (
    source           VARCHAR(30)  NOT NULL, -- 합친 원천
    source_policy_id VARCHAR(100) NOT NULL, -- 그 원천의 정책 ID
    policy_id        BIGINT       NOT NULL, -- 합쳐진 정책
    merged_at        DATETIME(6)  NOT NULL, -- 합친 시각(한국 시간)
    PRIMARY KEY (source, source_policy_id),
    CONSTRAINT uk_policy_merged_sources_policy_source UNIQUE (policy_id, source),
    CONSTRAINT fk_policy_merged_sources_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);

-- 정책의 대상 지역(region_scope가 LOCAL일 때). 정책 목록의 지역 필터·카드 지역과 정책 검색 regionCode(API-036)에 쓴다.
-- 코드는 회원 거주지·판정 규칙과 같은 법정동 코드 앞자리라 '정책 코드로 시작하는 곳에 사는 사람이 대상'으로 비교한다(11이면 서울 전체, 11440이면 마포구).
-- 원천별: 온통청년은 거주지역 코드(zipCd, 시도 15곳 이상이면 전국), 복지로 지자체는 시도·시군구 이름, 정부24는 소관기관이 지자체일 때 그 기관명,
-- 한국장학재단은 운영기관이 지자체일 때 그 기관명. 복지로 중앙부처와 부처·공공기관 소관 정부24 서비스는 전국이다.
-- 시군구 이름을 코드로 바꿀 공통 지역 코드표(API-014)가 아직 없어서, 이름만 주는 원천은 시도 코드에 시군구 이름을 붙인다.
-- 수집할 때마다 그 정책을 처음 넣은 원천의 값으로 맞춘다(합친 원천은 건드리지 않는다).
CREATE TABLE policy_regions (
    policy_id   BIGINT       NOT NULL,
    region_code VARCHAR(10)  NOT NULL, -- 법정동 코드 앞자리: 시도 2자리(11) 또는 시군구 5자리(11440)
    region_name VARCHAR(100) NOT NULL, -- 화면 이름(서울특별시, 서울특별시 마포구)
    PRIMARY KEY (policy_id, region_code),
    CONSTRAINT fk_policy_regions_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);
CREATE INDEX idx_policy_regions_code ON policy_regions (region_code);
