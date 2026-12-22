-- ONB-02 가입 약관 화면에 맞춘 동의 항목 문구: 화면 표시 버전, 본문 첫 줄, 안내 상자, 수집 항목·목적·보유 기간 표 (API-010·011) (MySQL)
-- 표는 collected_items·purpose·retention을 '|'로 나눈 같은 순서의 행으로 읽는다. 목적·보유 기간이 하나면 모든 행에 같다.
-- summary는 화면에서 체크 항목 아래 한 줄 안내로 쓴다.
ALTER TABLE consent_terms ADD COLUMN version_label VARCHAR(20);
ALTER TABLE consent_terms ADD COLUMN lead_text VARCHAR(300);
ALTER TABLE consent_terms ADD COLUMN notice_title VARCHAR(100);
ALTER TABLE consent_terms ADD COLUMN notice_body VARCHAR(500);

UPDATE consent_terms SET version_label = '1.0' WHERE version = '2026-12-01';

UPDATE consent_terms
   SET title = '서비스 이용약관',
       summary = NULL,
       lead_text = '혜택바로를 이용할 때 지켜야 할 기본 약속이에요.'
 WHERE consent_type = 'TERMS' AND version = '2026-12-01';

UPDATE consent_terms
   SET title = '개인정보 수집·이용 동의',
       summary = NULL,
       lead_text = '판정에 필요한 항목만 수집해요. 주민등록번호는 받지 않아요.',
       collected_items = '이메일, 생년월|거주 지역, 가구원 수, 혼인 상태, 학업·취업·주거 상태, 한부모·기초생활수급 여부|가구 소득·재산 구간 (암호화 저장)|서비스 이용 기록',
       purpose = '회원 식별, 만 나이 계산|맞춤 정책 판정|소득 기준 비교|부정 이용 방지',
       retention = '탈퇴 시까지|탈퇴 시까지|탈퇴 시까지|3개월',
       notice_title = '동의를 철회할 수 있어요',
       notice_body = '마이페이지 > 개인정보 관리에서 언제든 철회할 수 있고, 철회하면 해당 정보는 지체 없이 파기해요.'
 WHERE consent_type = 'PRIVACY_REQUIRED' AND version = '2026-12-01';

UPDATE consent_terms
   SET title = '만 14세 이상입니다',
       summary = NULL,
       lead_text = '만 14세 미만은 법정대리인 동의 없이 가입할 수 없어요.',
       notice_title = '확인 내용',
       notice_body = '본인이 만 14세 이상임을 확인합니다. 가입 후 입력한 생년월로 만 나이를 다시 확인해요.'
 WHERE consent_type = 'AGE_14_OR_OLDER' AND version = '2026-12-01';

UPDATE consent_terms
   SET title = '민감정보(장애·보훈 등) 처리 동의',
       summary = '동의하지 않으면 관련 조건은 ''확인 필요''로 표시돼요.',
       lead_text = '장애·보훈처럼 일부 정책 판정에 필요한 정보예요.',
       collected_items = '장애 여부, 국가보훈대상 여부, 다문화가족 여부',
       purpose = '관련 정책 조건 판정',
       retention = '탈퇴 또는 철회 시까지',
       notice_title = '동의하지 않아도 가입할 수 있어요',
       notice_body = '동의하지 않으면 관련 조건은 결과 화면에서 ''확인 필요''로 표시돼요.'
 WHERE consent_type = 'SENSITIVE' AND version = '2026-12-01';

UPDATE consent_terms
   SET title = '서류 사전 검토를 위한 파일 처리 동의',
       summary = '업로드할 때 다시 물어봐요.',
       collected_items = '올린 서류 파일(검토 직후 원본 삭제), 고유식별정보를 가린 서류 텍스트, 검토 결과'
 WHERE consent_type = 'DOCUMENT_UPLOAD' AND version = '2026-12-01';

UPDATE consent_terms
   SET title = '맞춤 정책·신청 일정 알림 수신',
       summary = '마감 임박·새 맞춤 정책·신청 일정을 알림함으로 알려 드려요.',
       collected_items = '알림 수신 설정, 관심 정책 목록'
 WHERE consent_type = 'NOTIFICATION' AND version = '2026-12-01';
