package com.example.benefit.domain.faq.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * API-144 FAQ 순서 변경 요청.
 *
 * @param faqIds 보여줄 순서대로 놓은 모든 FAQ의 faqId
 */
public record AdminFaqOrderRequest(@NotEmpty List<@NotNull Long> faqIds) {
}
