-- INC-01 기준중위소득 고시표의 50% 금액을 함께 둔다 (API-032) (MySQL)
-- 고시표의 50% 금액은 단순 반올림과 1원씩 다른 칸이 있어(예: 2027년 2인 4,480,645원의 50%는 2,240,322원) 계산하지 않고 표 값을 넣는다.
-- 2027년 값은 프론트(benefit-client) 소득 분석 화면이 고시표에서 옮긴 값이다. 운영자가 고시 원문으로 확인해야 한다.
-- 값이 없는 연도(2026년)는 API가 반올림해 계산한다. 기준액이 시드 값과 같은 행만 채운다(운영자가 다시 등록한 값은 그대로 둔다).
ALTER TABLE reference_value_rows ADD COLUMN half_amount BIGINT;

UPDATE reference_value_rows SET half_amount = 1368021
 WHERE bracket IS NULL AND household_size = 1 AND amount = 2736042
   AND reference_id IN (SELECT id FROM reference_values WHERE ref_type = 'MEDIAN_INCOME' AND base_year = 2027);
UPDATE reference_value_rows SET half_amount = 2240322
 WHERE bracket IS NULL AND household_size = 2 AND amount = 4480645
   AND reference_id IN (SELECT id FROM reference_values WHERE ref_type = 'MEDIAN_INCOME' AND base_year = 2027);
UPDATE reference_value_rows SET half_amount = 2859046
 WHERE bracket IS NULL AND household_size = 3 AND amount = 5718091
   AND reference_id IN (SELECT id FROM reference_values WHERE ref_type = 'MEDIAN_INCOME' AND base_year = 2027);
UPDATE reference_value_rows SET half_amount = 3464942
 WHERE bracket IS NULL AND household_size = 4 AND amount = 6929885
   AND reference_id IN (SELECT id FROM reference_values WHERE ref_type = 'MEDIAN_INCOME' AND base_year = 2027);
UPDATE reference_value_rows SET half_amount = 4031510
 WHERE bracket IS NULL AND household_size = 5 AND amount = 8063019
   AND reference_id IN (SELECT id FROM reference_values WHERE ref_type = 'MEDIAN_INCOME' AND base_year = 2027);
UPDATE reference_value_rows SET half_amount = 4564600
 WHERE bracket IS NULL AND household_size = 6 AND amount = 9129201
   AND reference_id IN (SELECT id FROM reference_values WHERE ref_type = 'MEDIAN_INCOME' AND base_year = 2027);
UPDATE reference_value_rows SET half_amount = 5076332
 WHERE bracket IS NULL AND household_size = 7 AND amount = 10152665
   AND reference_id IN (SELECT id FROM reference_values WHERE ref_type = 'MEDIAN_INCOME' AND base_year = 2027);
