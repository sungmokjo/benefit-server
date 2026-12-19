-- 보건복지부 기준 중위소득(월, 원) 2026·2027년. 서비스 시작에 필요해 승인된 상태(ACTIVE)로 넣는다.
-- 고시일(announced_at)은 고시 원문에서 확인하지 못해 비워 둔다. 운영자가 원문을 확인해 채워야 한다.
-- 8인 이상은 고시 원문을 확인한 운영자가 API-077로 등록한다.
INSERT INTO reference_values (ref_type, base_year, status, effective_from, effective_to, source_url,
                              announced_at, created_by, created_at, approved_by, approved_at)
VALUES ('MEDIAN_INCOME', 2026, 'ACTIVE', '2026-01-01', '2026-12-31', 'https://www.mohw.go.kr',
        NULL, 'seed', CURRENT_TIMESTAMP(6), 'seed', CURRENT_TIMESTAMP(6)),
       ('MEDIAN_INCOME', 2027, 'ACTIVE', '2027-01-01', '2027-12-31', 'https://www.mohw.go.kr',
        NULL, 'seed', CURRENT_TIMESTAMP(6), 'seed', CURRENT_TIMESTAMP(6));

INSERT INTO reference_value_rows (reference_id, row_order, household_size, amount)
SELECT r.id, v.row_order, v.household_size, v.amount
  FROM reference_values r
 CROSS JOIN (SELECT 0 AS row_order, 1 AS household_size, 2564238 AS amount
             UNION ALL SELECT 1, 2, 4199292
             UNION ALL SELECT 2, 3, 5359036
             UNION ALL SELECT 3, 4, 6494738
             UNION ALL SELECT 4, 5, 7556719
             UNION ALL SELECT 5, 6, 8555952
             UNION ALL SELECT 6, 7, 9515150) v
 WHERE r.ref_type = 'MEDIAN_INCOME' AND r.base_year = 2026;

INSERT INTO reference_value_rows (reference_id, row_order, household_size, amount)
SELECT r.id, v.row_order, v.household_size, v.amount
  FROM reference_values r
 CROSS JOIN (SELECT 0 AS row_order, 1 AS household_size, 2736042 AS amount
             UNION ALL SELECT 1, 2, 4480645
             UNION ALL SELECT 2, 3, 5718091
             UNION ALL SELECT 3, 4, 6929885
             UNION ALL SELECT 4, 5, 8063019
             UNION ALL SELECT 5, 6, 9129201
             UNION ALL SELECT 6, 7, 10152665) v
 WHERE r.ref_type = 'MEDIAN_INCOME' AND r.base_year = 2027;
