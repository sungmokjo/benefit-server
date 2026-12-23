package com.example.benefit.domain.referencevalue.entity;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * 기준값 한 행. 순서는 기준값의 목록 순서(row_order)다.
 *
 * @param bracket    학자금 지원구간 경곗값일 때만 값이 있다. 기준중위소득이면 null
 * @param amount     금액(원/월)
 * @param halfAmount 기준중위소득 고시표의 50% 금액(단순 반올림과 1원 다를 수 있다). 등록하지 않았으면 null
 */
@Embeddable
public record ReferenceValueRow(int householdSize, @Enumerated(EnumType.STRING) KosafBracket bracket, long amount,
                                Long halfAmount) {

    public ReferenceValueRow(int householdSize, KosafBracket bracket, long amount) {
        this(householdSize, bracket, amount, null);
    }
}
