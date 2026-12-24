package com.example.benefit.privacy.dto;

import com.example.benefit.privacy.SuspensionRequestStatus;

import java.time.OffsetDateTime;

/**
 * 운영자가 보는 처리 정지 요청. 회원이 보는 {@link SuspensionRequest}에 요청한 회원을 더했다.
 *
 * @param memberId   요청한 회원 번호
 * @param memberName 요청한 회원 이름. 소셜 로그인에서 받지 못했으면 null
 * @param dueAt      처리 기한(접수 후 10일)
 * @param resumedAt  회원이 처리를 다시 켠 시각. 완료했는데 null이면 지금 정지 중
 */
public record AdminSuspensionRequest(
        Long requestId,
        Long memberId,
        String memberName,
        String content,
        SuspensionRequestStatus status,
        String resultMessage,
        OffsetDateTime createdAt,
        OffsetDateTime dueAt,
        OffsetDateTime processedAt,
        OffsetDateTime resumedAt
) {
}
