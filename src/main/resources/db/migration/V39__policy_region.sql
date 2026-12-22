-- BEN-03 정책 지역. 정책이 어느 지역을 대상으로 하는지 (API-036 지역 필터) (MySQL)
--
-- region_code 규칙(행정표준 법정동 코드 앞자리):
--   NULL  = 전국 대상
--   2자리 = 시·도 전역 대상 (예: 11 = 서울특별시 전역)
--   5자리 = 특정 시·군·구 대상 (예: 11680 = 서울 강남구)
-- 값은 수집(DAT-01)이 채운다. 서비스는 읽기만 한다.
-- 시·도 코드로 필터하면 전국(NULL)·그 시·도(2자리)·그 안 시군구(5자리, 앞 2자리 일치)가 함께 걸린다.
ALTER TABLE policies
    ADD COLUMN region_code VARCHAR(10) NULL AFTER organization;

CREATE INDEX idx_policies_region ON policies (region_code);
