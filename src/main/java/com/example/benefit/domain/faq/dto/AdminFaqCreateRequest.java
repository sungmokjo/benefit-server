package com.example.benefit.domain.faq.dto;

import com.example.benefit.faq.FaqCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * API-141 FAQ 등록 요청. 등록하면 맨 뒤에 놓인다.
 *
 * @param visible 회원에게 보일지
 */
public record AdminFaqCreateRequest(
        @NotNull FaqCategory category,
        @NotBlank @Size(max = 100) String question,
        @NotBlank @Size(max = 2000) String answer,
        @NotNull Boolean visible) {
}
