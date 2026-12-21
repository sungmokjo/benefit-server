package com.example.benefit.privacy.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 처리 정지 요청 본문. content: 정지를 원하는 처리(예: 맞춤 판정, 알림)와 이유.
 */
public record SuspensionRequestCreateRequest(@NotBlank @Size(max = 1000) String content) {
}
