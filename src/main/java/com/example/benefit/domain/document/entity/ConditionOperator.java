package com.example.benefit.domain.document.entity;

public enum ConditionOperator {
    EQ, NE, IN, NOT_IN, GT, GTE, LT, LTE;

    public boolean isMembership() {
        return this == IN || this == NOT_IN;
    }

    public boolean isNumericComparison() {
        return this == GT || this == GTE || this == LT || this == LTE;
    }
}
