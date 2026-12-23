package com.example.benefit.domain.faq.dto;

import com.example.benefit.faq.FaqCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * API-142 FAQ 수정 요청.
 *
 * @param visible 회원에게 보일지
 * @param version 조회할 때 받은 version
 */
public record AdminFaqUpdateRequest(
        @NotNull FaqCategory category,
        @NotBlank @Size(max = 100) String question,
        @NotBlank @Size(max = 2000) String answer,
        @NotNull Boolean visible,
        @NotNull Long version) {
}
