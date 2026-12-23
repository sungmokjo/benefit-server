-- 테스트용 정책 시드 (API-036 정책 목록 확인용). benefit DB에 직접 실행한다.
-- 예) mysql -h <DB 주소> -u benefit -p benefit < docs/seed-test-policies.sql
--
-- 주의
--  * 분야(category)·지역(region_code) 컬럼을 채워 분야·지역 필터로도 걸러진다.
--    category는 명세 5장 분야 enum, region_code는 시·도/시군구 코드(전국은 NULL).
--  * 마감일은 실행 시점 기준 상대일(DATE_ADD/SUB)이라, 넣는 순간의 dDay가 의미 있게 나온다.
--  * id 990001~990021은 시드 전용. 다시 실행해도 되도록 먼저 지우고 넣는다.

DELETE FROM policies WHERE id BETWEEN 990001 AND 990021;

INSERT INTO policies
  (id, name, organization, policy_type, category, region_code,
   apply_start_at, apply_end_at, apply_always_open, apply_period_text,
   source_url, target_text, support_content, amount_text, amount_value, amount_cycle, amount_exact,
   support_period_text, created_at, updated_at)
VALUES
-- 마감 임박(D-7 이내): 마감 임박순 정렬·deadlineSoon 확인용
(990001, '서울 청년월세 한시 특별지원', '서울특별시', 'CASH', 'HOUSING', '11',
  DATE_SUB(NOW(), INTERVAL 20 DAY), DATE_ADD(NOW(), INTERVAL 2 DAY), FALSE, NULL,
  'https://youth.seoul.go.kr', '서울 거주 만 19~34세 무주택 청년', '월세 일부 보조(주거 분야)', '월 최대 20만 원', 200000, 'MONTHLY', FALSE,
  '최대 12개월', DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY)),
(990002, '부산 청년 취업 성공수당', '부산광역시', 'CASH', 'EMPLOYMENT', '26',
  DATE_SUB(NOW(), INTERVAL 30 DAY), DATE_ADD(NOW(), INTERVAL 5 DAY), FALSE, NULL,
  'https://busan.go.kr', '부산 거주 미취업 청년', '취업 활동비 지원(취업·구직 분야)', '분기 50만 원', 500000, 'ONCE', TRUE,
  '6개월', DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY)),
(990003, '경기 수원 신혼부부 전세자금 이자지원', '경기도 수원시', 'LOAN', 'HOUSING', '41111',
  DATE_SUB(NOW(), INTERVAL 10 DAY), DATE_ADD(NOW(), INTERVAL 7 DAY), FALSE, NULL,
  'https://suwon.go.kr', '수원 거주 신혼부부', '전세자금 대출이자 보조(주거 분야)', '연 최대 150만 원', 1500000, 'YEARLY', FALSE,
  '2년', DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY)),

-- 마감 여유(미래, D-8 이상)
(990004, '전국 국가장학금 2027-1학기', '한국장학재단', 'SCHOLARSHIP', 'SCHOLARSHIP_EDU', NULL,
  DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_ADD(NOW(), INTERVAL 20 DAY), FALSE, NULL,
  'https://kosaf.go.kr', '대한민국 국적 대학 재학생(전국)', '등록금 지원(장학·교육비 분야)', '지원구간별 차등', NULL, NULL, FALSE,
  '2027학년도 1학기', DATE_SUB(NOW(), INTERVAL 4 DAY), DATE_SUB(NOW(), INTERVAL 4 DAY)),
(990005, '서울 중장년 재취업 훈련수당', '서울특별시', 'CASH', 'EMPLOYMENT', '11',
  DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_ADD(NOW(), INTERVAL 40 DAY), FALSE, NULL,
  'https://seoul.go.kr', '서울 거주 만 40~64세', '직업훈련 참여수당(취업·구직 분야)', '월 30만 원', 300000, 'MONTHLY', TRUE,
  '최대 6개월', DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY)),
(990006, '전국 청년 자산형성 지원(청년도약)', '금융위원회', 'SERVICE', 'ASSET', NULL,
  DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 60 DAY), FALSE, NULL,
  'https://fsc.go.kr', '총급여 기준 충족 청년(전국)', '만기 시 정부기여금 매칭(자산형성 분야)', '월 최대 2.4만 원 기여', 24000, 'MONTHLY', FALSE,
  '5년', DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY)),
(990007, '경기 생애최초 청년 월세 바우처', '경기도', 'VOUCHER', 'HOUSING', '41',
  DATE_SUB(NOW(), INTERVAL 7 DAY), DATE_ADD(NOW(), INTERVAL 90 DAY), FALSE, NULL,
  'https://gg.go.kr', '경기 거주 무주택 청년', '월세 바우처(주거 분야)', '월 20만 원 x 12', 200000, 'MONTHLY', TRUE,
  '12개월', DATE_SUB(NOW(), INTERVAL 7 DAY), DATE_SUB(NOW(), INTERVAL 7 DAY)),
(990008, '부산 다자녀 건강검진비 감면', '부산광역시', 'REDUCTION', 'HEALTH', '26',
  DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_ADD(NOW(), INTERVAL 45 DAY), FALSE, NULL,
  'https://busan.go.kr', '부산 거주 다자녀 가구', '건강검진 본인부담 감면(건강·의료 분야)', '검진비 50% 감면', NULL, NULL, FALSE,
  '연 1회', DATE_SUB(NOW(), INTERVAL 8 DAY), DATE_SUB(NOW(), INTERVAL 8 DAY)),
(990009, '전국 출산가구 첫만남 이용권', '보건복지부', 'VOUCHER', 'FAMILY', NULL,
  DATE_SUB(NOW(), INTERVAL 15 DAY), DATE_ADD(NOW(), INTERVAL 120 DAY), FALSE, NULL,
  'https://bokjiro.go.kr', '2026년 이후 출생아 보호자(전국)', '육아 바우처(결혼·출산·육아 분야)', '200만 원', 2000000, 'ONCE', TRUE,
  '출생 후 1년', DATE_SUB(NOW(), INTERVAL 9 DAY), DATE_SUB(NOW(), INTERVAL 9 DAY)),
(990010, '서울 저소득 1인가구 생활안정자금', '서울특별시', 'CASH', 'LIVING', '11',
  DATE_SUB(NOW(), INTERVAL 12 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), FALSE, NULL,
  'https://seoul.go.kr', '서울 거주 중위소득 60% 이하 1인가구', '생활비 지원(생활안정 분야)', '분기 40만 원', 400000, 'ONCE', TRUE,
  '1년', DATE_SUB(NOW(), INTERVAL 10 DAY), DATE_SUB(NOW(), INTERVAL 10 DAY)),
(990011, '전국 청년 교통비 환급', '국토교통부', 'CASH', 'LIVING', NULL,
  DATE_SUB(NOW(), INTERVAL 4 DAY), DATE_ADD(NOW(), INTERVAL 25 DAY), FALSE, NULL,
  'https://molit.go.kr', '만 19~34세 대중교통 이용자(전국)', '대중교통비 일부 환급(생활안정 분야)', '월 최대 2만 원', 20000, 'MONTHLY', FALSE,
  '상시(연중)', DATE_SUB(NOW(), INTERVAL 11 DAY), DATE_SUB(NOW(), INTERVAL 11 DAY)),
(990012, '경기 소상공인 경영안정 융자', '경기도', 'LOAN', 'LIVING', '41',
  DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_ADD(NOW(), INTERVAL 50 DAY), FALSE, NULL,
  'https://gg.go.kr', '경기 소재 소상공인', '저리 융자(생활안정 분야)', '최대 5천만 원', 50000000, 'ONCE', FALSE,
  '5년 분할상환', DATE_SUB(NOW(), INTERVAL 12 DAY), DATE_SUB(NOW(), INTERVAL 12 DAY)),

-- 아직 신청 시작 전(미래 시작)이지만 마감일은 미래 → dDay는 마감까지 남은 일수로 나온다
(990013, '서울 대학생 희망장학금(예정)', '서울장학재단', 'SCHOLARSHIP', 'SCHOLARSHIP_EDU', '11',
  DATE_ADD(NOW(), INTERVAL 10 DAY), DATE_ADD(NOW(), INTERVAL 40 DAY), FALSE, NULL,
  'https://hissf.or.kr', '서울 소재 대학 재학생', '장학금(장학·교육비 분야)', '학기당 100만 원', 1000000, 'ONCE', TRUE,
  '2027학년도 1학기', DATE_SUB(NOW(), INTERVAL 13 DAY), DATE_SUB(NOW(), INTERVAL 13 DAY)),
(990014, '전국 청년 문화누리카드(예정)', '문화체육관광부', 'VOUCHER', 'LIVING', NULL,
  DATE_ADD(NOW(), INTERVAL 5 DAY), DATE_ADD(NOW(), INTERVAL 35 DAY), FALSE, NULL,
  'https://mcst.go.kr', '기초수급·차상위 청년(전국)', '문화·여가 바우처(생활안정 분야)', '연 13만 원', 130000, 'YEARLY', TRUE,
  '연 1회', DATE_SUB(NOW(), INTERVAL 14 DAY), DATE_SUB(NOW(), INTERVAL 14 DAY)),

-- 상시 접수(마감일 없음) → dDay null
(990015, '전국 청년월세 한시 특별지원(상시)', '국토교통부', 'CASH', 'HOUSING', NULL,
  NULL, NULL, TRUE, '상시 접수 (예산 소진 시 마감)',
  'https://molit.go.kr', '무주택 청년(전국)', '월세 보조(주거 분야)', '월 최대 20만 원', 200000, 'MONTHLY', FALSE,
  '최대 12개월', DATE_SUB(NOW(), INTERVAL 15 DAY), DATE_SUB(NOW(), INTERVAL 15 DAY)),
(990016, '부산 어르신 무료 독감 예방접종(상시)', '부산광역시', 'SERVICE', 'HEALTH', '26',
  NULL, NULL, TRUE, '지정 의료기관 상시',
  'https://busan.go.kr', '부산 거주 만 65세 이상', '예방접종 지원(건강·의료 분야)', '무료', NULL, NULL, FALSE,
  '접종 시즌', DATE_SUB(NOW(), INTERVAL 16 DAY), DATE_SUB(NOW(), INTERVAL 16 DAY)),
(990017, '경기 아이돌봄 서비스 이용요금 지원(상시)', '경기도', 'SERVICE', 'FAMILY', '41',
  NULL, NULL, TRUE, '연중 상시',
  'https://gg.go.kr', '경기 거주 맞벌이·한부모 가구', '아이돌봄 비용 지원(결혼·출산·육아 분야)', '시간당 차등', NULL, NULL, FALSE,
  '연중', DATE_SUB(NOW(), INTERVAL 17 DAY), DATE_SUB(NOW(), INTERVAL 17 DAY)),

-- 이미 마감(과거) → 목록에는 나오되 dDay null, 마감 임박순에서는 맨 뒤
(990018, '서울 청년 어학시험 응시료 지원(마감)', '서울특별시', 'CASH', 'EMPLOYMENT', '11',
  DATE_SUB(NOW(), INTERVAL 60 DAY), DATE_SUB(NOW(), INTERVAL 10 DAY), FALSE, NULL,
  'https://seoul.go.kr', '서울 거주 취업준비 청년', '응시료 환급(취업·구직 분야)', '연 최대 10만 원', 100000, 'YEARLY', FALSE,
  '연 1회', DATE_SUB(NOW(), INTERVAL 18 DAY), DATE_SUB(NOW(), INTERVAL 18 DAY)),
(990019, '전국 근로자 휴가지원(마감)', '고용노동부', 'VOUCHER', 'LIVING', NULL,
  DATE_SUB(NOW(), INTERVAL 90 DAY), DATE_SUB(NOW(), INTERVAL 30 DAY), FALSE, NULL,
  'https://moel.go.kr', '중소기업 재직 근로자(전국)', '국내 여행경비 적립 지원(생활안정 분야)', '40만 원 적립', 400000, 'ONCE', TRUE,
  '당해 연도', DATE_SUB(NOW(), INTERVAL 19 DAY), DATE_SUB(NOW(), INTERVAL 19 DAY)),
(990020, '부산 신혼부부 주택 취득세 감면(마감)', '부산광역시', 'REDUCTION', 'HOUSING', '26',
  DATE_SUB(NOW(), INTERVAL 120 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY), FALSE, NULL,
  'https://busan.go.kr', '부산 신규 주택 취득 신혼부부', '취득세 감면(주거 분야)', '최대 50% 감면', NULL, NULL, FALSE,
  '취득일 기준', DATE_SUB(NOW(), INTERVAL 20 DAY), DATE_SUB(NOW(), INTERVAL 20 DAY)),

-- 날짜로 못 바꾸는 신청기간 원문만 있는 경우(apply_period_text)
(990021, '경기 중장년 디지털 역량 교육', '경기도', 'SERVICE', 'EMPLOYMENT', '41',
  NULL, NULL, FALSE, '교육 과정별 모집 공고 참조',
  'https://gg.go.kr', '경기 거주 만 50세 이상', '디지털 교육 제공(취업·구직 분야)', '무료', NULL, NULL, FALSE,
  '과정별 상이', DATE_SUB(NOW(), INTERVAL 21 DAY), DATE_SUB(NOW(), INTERVAL 21 DAY));
