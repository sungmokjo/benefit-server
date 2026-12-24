package com.example.benefit.privacy.dto;

import com.example.benefit.privacy.SuspensionRequestStatus;

import java.time.OffsetDateTime;

/**
 * 처리 정지 요청. dueAt은 처리 기한(접수 후 10일), 처리 전이면 resultMessage·processedAt은 null.
 * resumedAt은 회원이 처리를 다시 켠 시각이고, 완료(COMPLETED)했는데 null이면 지금 정지 중이다.
 */
public record SuspensionRequest(
        Long requestId,
        String content,
        SuspensionRequestStatus status,
        String resultMessage,
        OffsetDateTime createdAt,
        OffsetDateTime dueAt,
        OffsetDateTime processedAt,
        OffsetDateTime resumedAt
) {
}
