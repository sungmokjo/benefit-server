package com.example.benefit.domain.consent.dto;

import com.example.benefit.domain.consent.entity.ConsentType;
import java.time.LocalDate;
import java.util.List;

/** API-010 동의 항목 목록. */
public record TermsResponse(List<Item> items) {

    public record Item(
            ConsentType type,
            String title,
            boolean required,
            LocalDate version,
            String summary,
            String purpose,
            List<String> items,
            String retention,
            String detailUrl
    ) {
    }
}
