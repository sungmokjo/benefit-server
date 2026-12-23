package com.example.benefit.inquiry.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * API-124 1:1 문의 등록 요청.
 * category: ACCOUNT / BENEFIT / JUDGMENT / APPLICATION / BUG / ETC
 * replyEmail(선택): 답변을 메일로도 받을 주소. 비우면 알림함으로만 알린다.
 */
public record InquiryCreateRequest(
        @NotBlank String category,
        @NotBlank @Size(max = 100) String title,
        @NotBlank @Size(max = 2000) String content,
        @Email @Size(max = 320) String replyEmail
) {

    /** 답장 메일 없이 문의할 때. */
    public InquiryCreateRequest(String category, String title, String content) {
        this(category, title, content, null);
    }
}
