package com.example.benefit.domain.document.service;

public enum RuleOutcome {
    MATCH, NO_MATCH, UNKNOWN;

    RuleOutcome negate() {
        return switch (this) {
            case MATCH -> NO_MATCH;
            case NO_MATCH -> MATCH;
            case UNKNOWN -> UNKNOWN;
        };
    }

    static RuleOutcome of(boolean matched) {
        return matched ? MATCH : NO_MATCH;
    }
}
