package com.example.benefit.domain.notice.dto;

import jakarta.validation.constraints.NotNull;

/**
 * API-136 공지 상단 고정 요청.
 *
 * @param version 조회할 때 받은 version
 */
public record AdminNoticePinRequest(@NotNull Boolean pinned, @NotNull Long version) {
}
