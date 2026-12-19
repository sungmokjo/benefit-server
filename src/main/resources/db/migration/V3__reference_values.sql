-- INC-03 판정 기준값. 운영자가 초안(DRAFT)으로 등록하고, 등록자와 다른 승인 담당자가 승인하면 ACTIVE가 된다.
-- 같은 유형의 ACTIVE 기준끼리는 적용 기간이 겹치지 않는다(등록·승인 때 확인). 그래서 날짜 하나에 적용 기준은 하나다.
CREATE TABLE reference_values (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    ref_type       VARCHAR(50)   NOT NULL,
    base_year      INT           NOT NULL,
    status         VARCHAR(20)   NOT NULL,
    effective_from DATE          NOT NULL,
    effective_to   DATE          NOT NULL,
    source_url     VARCHAR(1000) NOT NULL,
    announced_at   DATE,
    created_by     VARCHAR(100)  NOT NULL,
    created_at     DATETIME(6)   NOT NULL,
    approved_by    VARCHAR(100),
    approved_at    DATETIME(6),
    PRIMARY KEY (id)
);

CREATE INDEX idx_reference_values_type_status ON reference_values (ref_type, status);

-- 기준값 행. 기준중위소득은 가구원 수별 금액, 학자금 지원구간 경곗값은 구간·가구원 수별 금액이다.
CREATE TABLE reference_value_rows (
    reference_id   BIGINT      NOT NULL,
    row_order      INT         NOT NULL,
    household_size INT         NOT NULL,
    bracket        VARCHAR(10),
    amount         BIGINT      NOT NULL,
    PRIMARY KEY (reference_id, row_order),
    CONSTRAINT fk_reference_value_rows_reference FOREIGN KEY (reference_id) REFERENCES reference_values (id)
);
