package com.example.benefit.domain.income.entity;

import com.example.benefit.domain.income.dto.IncomeBasisType;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 정책 소득 기준 한 줄(운영자 정규화본). 이 서비스에서는 읽기만 한다. */
@Getter
@Entity
@Table(name = "policy_income_rules")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyIncomeRule {

    @Id
    private Long id;

    private Long policyId;

    @Enumerated(EnumType.STRING)
    private IncomeBasisType basisType;

    private String criterionText;

    private BigDecimal maxRatioPercent;

    @Enumerated(EnumType.STRING)
    private KosafBracket maxKosafBracket;

    private String sourceExcerpt;

    private String sourceUrl;

    private int sortOrder;
}
