package com.example.benefit.domain.referencevalue.entity;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * 기준값 한 행. 순서는 기준값의 목록 순서(row_order)다.
 *
 * @param bracket 학자금 지원구간 경곗값일 때만 값이 있다. 기준중위소득이면 null
 * @param amount  금액(원/월)
 */
@Embeddable
public record ReferenceValueRow(int householdSize, @Enumerated(EnumType.STRING) KosafBracket bracket, long amount) {
}
