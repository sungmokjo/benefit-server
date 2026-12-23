package com.example.benefit.domain.notice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 공지에 붙이는 링크.
 *
 * @param label 화면에 보이는 이름 (100자까지)
 * @param url https:// 주소만 넣을 수 있다
 */
public record AdminNoticeLink(
        @NotBlank @Size(max = 100) String label,
        @NotBlank @Size(max = 1000) String url) {
}
