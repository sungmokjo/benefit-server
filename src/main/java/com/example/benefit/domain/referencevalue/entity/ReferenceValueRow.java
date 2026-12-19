package com.example.benefit.domain.referencevalue.entity;

import org.springframework.data.relational.core.mapping.Table;

/**
 * 기준값 한 행.
 *
 * @param bracket 학자금 지원구간 경곗값일 때만 값이 있다. 기준중위소득이면 null
 * @param amount  금액(원/월)
 */
@Table("reference_value_rows")
public record ReferenceValueRow(int householdSize, KosafBracket bracket, long amount) {
}
