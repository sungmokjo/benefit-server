package com.example.benefit.inquiry.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 운영자: 1:1 문의 답변 등록 요청.
 */
public record InquiryAnswerRequest(@NotBlank @Size(max = 5000) String answer) {
}
