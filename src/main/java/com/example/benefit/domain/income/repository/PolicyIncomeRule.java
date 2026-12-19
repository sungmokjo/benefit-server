package com.example.benefit.domain.income.repository;

import com.example.benefit.domain.income.dto.IncomeBasisType;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import java.math.BigDecimal;

/** 정책 소득 기준 한 줄(운영자 정규화본). */
public record PolicyIncomeRule(Long id, Long policyId, IncomeBasisType basisType, String criterionText,
                               BigDecimal maxRatioPercent, KosafBracket maxKosafBracket, String sourceExcerpt,
                               String sourceUrl, int sortOrder) {
}
