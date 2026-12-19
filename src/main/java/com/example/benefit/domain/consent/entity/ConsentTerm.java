package com.example.benefit.domain.consent.entity;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/** 동의 항목의 한 버전. collectedItems는 '|' 구분. */
public record ConsentTerm(
        ConsentType consentType,
        LocalDate version,
        String title,
        boolean mandatory,
        String summary,
        String purpose,
        String collectedItems,
        String retention,
        LocalDate effectiveFrom
) {

    public List<String> collectedItemList() {
        if (collectedItems == null || collectedItems.isBlank()) {
            return List.of();
        }
        return Arrays.stream(collectedItems.split("\\|")).map(String::strip).filter(item -> !item.isEmpty()).toList();
    }
}
