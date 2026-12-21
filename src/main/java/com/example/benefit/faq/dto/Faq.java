package com.example.benefit.faq.dto;

import com.example.benefit.faq.FaqCategory;

/**
 * API-123 FAQ 항목.
 */
public record Faq(
        Long faqId,
        FaqCategory category,
        String categoryLabel,
        String question,
        String answer
) {
}
